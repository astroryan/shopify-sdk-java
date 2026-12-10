package io.github.astroryan.commerce.testing;

import okhttp3.mockwebserver.MockWebServer;

import javax.net.ServerSocketFactory;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * The one place where a test gets a server on this machine. A server made here never listens on a port
 * that another program on a developer's machine sends requests to.
 *
 * <p>Why: a {@link MockWebServer} answers any request with the next queued answer. The JetBrains MCP proxy
 * ({@code @jetbrains/mcp-proxy}, started by coding agents and IDE integrations) looks for an IDE by
 * requesting {@code GET /api/mcp/list_tools} on every port from 63342 to 63352 of {@code 127.0.0.1}, every
 * ten seconds per running proxy. Those ports are among the ones the kernel hands out to a server that asks
 * for any free port, so now and then a test's server got one, and the proxy's request took the answer
 * queued for the SDK's next request: a read timeout after 30 s, or a request too many in the count.
 *
 * <p>How: a socket that the kernel bound to such a port is kept open, unused, until another port is found,
 * and closed then. No port is chosen first and bound later, so no other process can take it in between.
 *
 * <p>The copy of this file in {@code build-logic/src/test/resources/openapi/fixture} is for the project
 * there, which is built on its own and cannot use the core's test fixtures; {@code LocalServerStartsTest}
 * holds the two files equal and fails when a test starts a server another way.
 */
public final class LocalServers {

    /** The first and the last port that the JetBrains MCP proxy asks ({@code findWorkingIDEEndpoint} in its source). */
    static final int FIRST_ASKED_PORT = 63342;
    static final int LAST_ASKED_PORT = 63352;

    private LocalServers() {
    }

    /**
     * A mock server, not started. Configure and start it as any other; started on a port of its own
     * choice ({@code start(port)}) it fails.
     */
    public static MockWebServer mockWebServer() {
        return mockWebServer(LocalServers::askedByAnotherProgram);
    }

    /** A socket that listens on a free port of {@code 127.0.0.1}, for a test that is its own server. */
    public static ServerSocket listen() throws IOException {
        return listen(InetAddress.getByName("127.0.0.1"), LocalServers::askedByAnotherProgram);
    }

    static boolean askedByAnotherProgram(int port) {
        return port >= FIRST_ASKED_PORT && port <= LAST_ASKED_PORT;
    }

    static MockWebServer mockWebServer(IntPredicate refused) {
        MockWebServer server = new MockWebServer();
        server.setServerSocketFactory(new ServerSocketFactory() {
            @Override
            public ServerSocket createServerSocket() throws IOException {
                // the address MockWebServer.start() binds
                return listen(InetAddress.getByName("localhost"), refused);
            }

            @Override
            public ServerSocket createServerSocket(int port) {
                throw new UnsupportedOperationException("LocalServers chooses the port");
            }

            @Override
            public ServerSocket createServerSocket(int port, int backlog) {
                throw new UnsupportedOperationException("LocalServers chooses the port");
            }

            @Override
            public ServerSocket createServerSocket(int port, int backlog, InetAddress address) {
                throw new UnsupportedOperationException("LocalServers chooses the port");
            }
        });
        return server;
    }

    static ServerSocket listen(InetAddress address, IntPredicate refused) throws IOException {
        List<ServerSocket> held = new ArrayList<>();
        try {
            while (true) {
                Listening socket = new Listening();
                socket.listenOn(address);
                if (!refused.test(socket.getLocalPort())) {
                    return socket;
                }
                // kept open for now: closed at once, its port could be handed out again
                held.add(socket);
                if (held.size() > 1000) {
                    throw new IOException("No port that a test server may use among " + held.size() + " free ports");
                }
            }
        } finally {
            for (ServerSocket socket : held) {
                socket.close();
            }
        }
    }

    /** A socket that is already listening when MockWebServer binds it. */
    private static final class Listening extends ServerSocket {

        Listening() throws IOException {
        }

        void listenOn(InetAddress address) throws IOException {
            super.bind(new InetSocketAddress(address, 0), 50);
        }

        @Override
        public void bind(SocketAddress endpoint, int backlog) throws IOException {
            InetSocketAddress wanted = (InetSocketAddress) endpoint;
            if (wanted.getPort() != 0 || !wanted.getAddress().equals(getInetAddress())) {
                close();
                throw new IllegalArgumentException("A test server listens on the port that LocalServers gave it ("
                        + getLocalSocketAddress() + "), not on " + endpoint + ": start it without a port");
            }
        }
    }
}
