package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.observe.RetryEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Who sends a request a second time when a pooled connection is no longer good.
 *
 * Reactor Netty's own "retry once" is switched off in the transport ({@code HttpClient.disableRetry(true)}),
 * so the {@link RetryPolicy} is the only place that sends a request again. These tests hold both sides:
 * a write whose connection fails is sent once and fails, and a safe read on a stale pooled connection
 * still succeeds for the caller, because the policy sends it again. The server is a plain socket, so
 * that it can count every request it reads and drop a connection with or without a TCP reset.
 */
class TransportResendTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");
    private static final byte[] ORDER = "{\"order\":1}".getBytes(StandardCharsets.UTF_8);

    private ReactorNettyHttpTransport transport;
    private ApiCallExecutor executor;
    private ScriptedServer server;
    private final List<RetryEvent> retries = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        transport = new ReactorNettyHttpTransport(Duration.ofSeconds(5), Duration.ofSeconds(5));
        executor = ApiCallExecutor.builder().transport(transport).authorizer((call, token) -> call)
            .listeners(List.of(new CommerceListener() {
                @Override
                public void onRetry(RetryEvent event) {
                    retries.add(event);
                }
            }))
            .build();
    }

    @AfterEach
    void tearDown() {
        transport.close();
        if (server != null) {
            server.close();
        }
    }

    /**
     * An order request that arrives as a later request of a connection (a pooled one) is dropped, the first
     * time it arrives; as the first request of a connection it is answered, and so are a second arrival of
     * the same request and every warm-up.
     */
    private static Script dropOrdersOnAPooledConnection(Action drop) {
        java.util.Set<String> arrived = java.util.concurrent.ConcurrentHashMap.newKeySet();
        return (method, path, numberOnConnection) ->
            path.startsWith("/orders") && arrived.add(path) && numberOnConnection > 0 ? drop : Action.ANSWER;
    }

    /**
     * Runs a warm-up and then the call, until the call went out on the connection of a warm-up. The pool
     * gets a connection back a moment after its response was handed to the caller, so under load the next
     * request can open a second connection instead: such a round shows nothing and is repeated. What every
     * round holds, pooled or not, is checked by {@code round} itself.
     *
     * @param round takes the path of the call and returns the call's failure, or null when it was answered
     * @return the failure of the round whose call was dropped on a pooled connection
     */
    private CommerceException onAPooledConnection(String method, java.util.function.Function<String, CommerceException> round) {
        for (int number = 0; number < 50; number++) {
            get("/warm-up/" + number, ReplaySafety.SAFE);
            String path = "/orders/" + number;
            CommerceException failure = round.apply(path);
            boolean pooled = server.requests.stream()
                .anyMatch(request -> request.startsWith(method + " " + path + " ") && !request.contains("(request 0 of"));
            if (pooled) {
                return failure;
            }
            // Not pooled: the server answered it as the first request of a new connection, once
            assertThat(failure).as("%s was not dropped by the server: %s", path, server.requests).isNull();
            assertThat(server.count(method + " " + path)).isEqualTo(1);
        }
        throw new AssertionError("In 50 rounds no call went out on a pooled connection: " + server.requests);
    }

    @Test
    @DisplayName("An unsafe POST whose pooled connection is reset after the request was read is sent once and fails")
    void anUnsafePostOnAPooledConnectionThatIsResetIsSentOnce() {
        // The second request of a connection gets a TCP reset instead of an answer; a POST that came
        // again would be the first request of a new connection and would be answered
        server = new ScriptedServer(dropOrdersOnAPooledConnection(Action.RESET));
        String[] dropped = new String[1];

        CommerceException failure = onAPooledConnection("POST", path -> {
            dropped[0] = path;
            return catchThrowableOfType(CommerceException.class, () -> post(path));
        });

        assertThat(failure).as("the POST was answered, so it was sent a second time: %s", server.requests).isNotNull();
        assertThat(failure.kind()).isEqualTo(ErrorKind.TRANSPORT);
        assertThat(server.count("POST " + dropped[0])).as("deliveries of the dropped POST: %s", server.requests).isEqualTo(1);
        assertThat(retries).isEmpty();
    }

    @Test
    @DisplayName("An unsafe POST whose pooled connection is closed without an answer is sent once and fails")
    void anUnsafePostOnAPooledConnectionThatIsClosedWithoutAnAnswerIsSentOnce() {
        server = new ScriptedServer(dropOrdersOnAPooledConnection(Action.CLOSE));
        String[] dropped = new String[1];

        CommerceException failure = onAPooledConnection("POST", path -> {
            dropped[0] = path;
            return catchThrowableOfType(CommerceException.class, () -> post(path));
        });

        assertThat(failure).as("the POST was answered, so it was sent a second time: %s", server.requests).isNotNull();
        assertThat(failure.kind()).isEqualTo(ErrorKind.TRANSPORT);
        assertThat(server.count("POST " + dropped[0])).as("deliveries of the dropped POST: %s", server.requests).isEqualTo(1);
        assertThat(retries).isEmpty();
    }

    @Test
    @DisplayName("A safe GET whose pooled connection is reset is sent again by the retry policy and succeeds")
    void aSafeGetOnAPooledConnectionThatIsResetIsSentAgainByThePolicy() {
        // The pooled connection is stale: its second request gets a reset. The policy sends the safe
        // read again, on a new connection, where it is the first request and is answered
        server = new ScriptedServer(dropOrdersOnAPooledConnection(Action.RESET));
        String[] dropped = new String[1];

        CommerceException failure = onAPooledConnection("GET", path -> {
            dropped[0] = path;
            return catchThrowableOfType(CommerceException.class,
                () -> assertThat(get(path, ReplaySafety.SAFE).status()).isEqualTo(200));
        });

        assertThat(failure).as("the caller of the safe read on a stale connection got a failure").isNull();
        // Dropped once on the pooled connection, then sent again by the policy and answered
        assertThat(server.count("GET " + dropped[0])).as("arrivals of the read: %s", server.requests).isEqualTo(2);
        assertThat(retries).extracting(RetryEvent::reason).containsExactly(ErrorKind.TRANSPORT);
    }

    @Test
    @DisplayName("A safe GET whose pooled connection is closed without an answer is sent again by the retry policy and succeeds")
    void aSafeGetOnAPooledConnectionThatIsClosedIsSentAgainByThePolicy() {
        server = new ScriptedServer(dropOrdersOnAPooledConnection(Action.CLOSE));
        String[] dropped = new String[1];

        CommerceException failure = onAPooledConnection("GET", path -> {
            dropped[0] = path;
            return catchThrowableOfType(CommerceException.class,
                () -> assertThat(get(path, ReplaySafety.SAFE).status()).isEqualTo(200));
        });

        assertThat(failure).as("the caller of the safe read on a stale connection got a failure").isNull();
        assertThat(server.count("GET " + dropped[0])).as("arrivals of the read: %s", server.requests).isEqualTo(2);
        assertThat(retries).hasSize(1);
    }

    @Test
    @DisplayName("A GET that is not marked safe is not sent again after a reset")
    void anUnsafeGetOnAPooledConnectionThatIsResetIsSentOnce() {
        server = new ScriptedServer(dropOrdersOnAPooledConnection(Action.RESET));
        String[] dropped = new String[1];

        CommerceException failure = onAPooledConnection("GET", path -> {
            dropped[0] = path;
            return catchThrowableOfType(CommerceException.class, () -> get(path, ReplaySafety.UNSAFE));
        });

        assertThat(failure).as("the GET was answered, so it was sent a second time: %s", server.requests).isNotNull();
        assertThat(failure.kind()).isEqualTo(ErrorKind.TRANSPORT);
        assertThat(server.count("GET " + dropped[0])).isEqualTo(1);
        assertThat(retries).isEmpty();
    }

    @Test
    @DisplayName("After the server closed the pooled connection, a POST reaches it once, on a new connection")
    void aPostAfterTheServerClosedThePooledConnectionReachesItOnce() {
        // Every GET is answered and its connection closed, so each POST finds a pooled connection that is
        // closed or closing. Whatever the race between the close and the POST: never two copies.
        server = new ScriptedServer((method, path, numberOnConnection) ->
            method.equals("GET") ? Action.ANSWER_AND_CLOSE : Action.ANSWER);

        int answered = 0;
        for (int round = 0; round < 200; round++) {
            get("/warm-up/" + round, ReplaySafety.SAFE);
            String path = "/orders/" + round;
            try {
                post(path);
                answered++;
                assertThat(server.count("POST " + path)).as(path).isEqualTo(1);
            } catch (CommerceException failure) {
                // The POST was written into the closing connection: it is not sent again
                assertThat(failure.kind()).isEqualTo(ErrorKind.TRANSPORT);
                assertThat(server.count("POST " + path)).as(path).isLessThanOrEqualTo(1);
            }
        }
        // The usual outcome: the pool has seen the close and the POST goes out on a new connection
        assertThat(answered).isGreaterThan(0);
    }

    private HttpResult get(String path, ReplaySafety safety) {
        return executor.execute(STORE, "read", new HttpCall("GET", uri(path), Map.of(), null), safety).block(TIMEOUT);
    }

    private HttpResult post(String path) {
        HttpCall call = new HttpCall("POST", uri(path), Map.of("Content-Type", List.of("application/json")), ORDER);
        return executor.execute(STORE, "create-order", call, ReplaySafety.UNSAFE).block(TIMEOUT);
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.port() + path);
    }

    private enum Action {
        /** 200, and the connection stays open. */
        ANSWER,
        /** 200, then the connection is closed. */
        ANSWER_AND_CLOSE,
        /** No answer: the connection is closed in the normal way. */
        CLOSE,
        /** No answer: the connection is dropped with a TCP reset. */
        RESET
    }

    private interface Script {
        Action on(String method, String path, int numberOnConnection);
    }

    /** An HTTP/1.1 server on a plain socket that records every request it has read completely. */
    private static final class ScriptedServer implements AutoCloseable {

        private static final byte[] RESPONSE =
            "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n{}".getBytes(StandardCharsets.US_ASCII);

        final List<String> requests = new CopyOnWriteArrayList<>();
        private final List<Socket> connections = new CopyOnWriteArrayList<>();
        private final ServerSocket listening;
        private final Script script;

        ScriptedServer(Script script) {
            this.script = script;
            try {
                listening = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Thread acceptor = new Thread(this::accept, "scripted-server");
            acceptor.setDaemon(true);
            acceptor.start();
        }

        int port() {
            return listening.getLocalPort();
        }

        long count(String requestLine) {
            return requests.stream().filter(request -> request.startsWith(requestLine + " ")).count();
        }

        private void accept() {
            for (int number = 0; ; number++) {
                Socket connection;
                try {
                    connection = listening.accept();
                } catch (IOException closed) {
                    return;
                }
                connections.add(connection);
                int connectionNumber = number;
                Thread handler = new Thread(() -> serve(connection, connectionNumber), "scripted-server-" + number);
                handler.setDaemon(true);
                handler.start();
            }
        }

        private void serve(Socket connection, int connectionNumber) {
            try (connection) {
                InputStream in = connection.getInputStream();
                for (int number = 0; ; number++) {
                    String head = readHead(in);
                    if (head == null) {
                        return;
                    }
                    in.readNBytes(contentLength(head));
                    String[] requestLine = head.substring(0, head.indexOf("\r\n")).split(" ");
                    requests.add(requestLine[0] + " " + requestLine[1] + " (request " + number + " of connection "
                        + connectionNumber + ")");
                    Action action = script.on(requestLine[0], requestLine[1], number);
                    if (action == Action.ANSWER || action == Action.ANSWER_AND_CLOSE) {
                        connection.getOutputStream().write(RESPONSE);
                        connection.getOutputStream().flush();
                    }
                    if (action == Action.RESET) {
                        // Closing with a linger time of zero sends RST instead of FIN
                        connection.setSoLinger(true, 0);
                    }
                    if (action != Action.ANSWER) {
                        return;
                    }
                }
            } catch (IOException e) {
                // The client closed or reset the connection
            }
        }

        // The request line and the headers, or null when the client closed the connection before a request
        private static String readHead(InputStream in) throws IOException {
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int matched = 0;
            while (matched < 4) {
                int next = in.read();
                if (next < 0) {
                    return null;
                }
                head.write(next);
                matched = next == "\r\n\r\n".charAt(matched) ? matched + 1 : (next == '\r' ? 1 : 0);
            }
            return head.toString(StandardCharsets.US_ASCII);
        }

        private static int contentLength(String head) {
            for (String line : head.split("\r\n")) {
                if (line.toLowerCase(Locale.ROOT).startsWith("content-length:")) {
                    return Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
                }
            }
            return 0;
        }

        @Override
        public void close() {
            try {
                listening.close();
                for (Socket connection : connections) {
                    connection.close();
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
