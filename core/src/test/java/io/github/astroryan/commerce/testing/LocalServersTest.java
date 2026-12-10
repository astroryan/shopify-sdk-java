package io.github.astroryan.commerce.testing;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntPredicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A test server never listens on a port that another program of the machine sends requests to. Which port
 * the kernel hands out cannot be arranged, so the tests refuse the first ports it does hand out, whatever
 * they are, and separately hold the range that is refused outside these tests.
 */
class LocalServersTest {

    private final List<Integer> offered = new CopyOnWriteArrayList<>();
    // The first three ports the kernel offers are taken as ports that another program asks
    private final IntPredicate firstThreeRefused = port -> {
        offered.add(port);
        return offered.size() <= 3;
    };

    @Test
    void aMockServerWhoseFirstPortsAreRefusedServesOnTheNextOne() throws Exception {
        MockWebServer server = LocalServers.mockWebServer(firstThreeRefused);
        try {
            server.enqueue(new MockResponse().setBody("answer"));
            server.start();

            assertThat(offered).hasSize(4).doesNotHaveDuplicates();
            assertThat(server.getPort()).isEqualTo(offered.get(3));
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getPort() + "/")).build(),
                HttpResponse.BodyHandlers.ofString());
            assertThat(response.body()).isEqualTo("answer");
            assertThat(server.getRequestCount()).isEqualTo(1);
            // and nothing is left listening on the refused ports
            for (int refused : offered.subList(0, 3)) {
                assertThatThrownBy(() -> new Socket("127.0.0.1", refused).close()).isInstanceOf(ConnectException.class);
            }
        } finally {
            server.shutdown();
        }
    }

    @Test
    void aPlainSocketWhoseFirstPortsAreRefusedListensOnTheNextOne() throws Exception {
        try (ServerSocket socket = LocalServers.listen(InetAddress.getByName("127.0.0.1"), firstThreeRefused)) {
            assertThat(offered).hasSize(4).doesNotHaveDuplicates();
            assertThat(socket.getLocalPort()).isEqualTo(offered.get(3));
            try (Socket client = new Socket("127.0.0.1", socket.getLocalPort()); Socket accepted = socket.accept()) {
                assertThat(accepted.getPort()).isEqualTo(client.getLocalPort());
            }
        }
    }

    @Test
    void thePortsTheJetBrainsMcpProxyAsksAreTheOnesRefused() {
        assertThat(LocalServers.askedByAnotherProgram(63341)).isFalse();
        for (int port = 63342; port <= 63352; port++) {
            assertThat(LocalServers.askedByAnotherProgram(port)).as("port %d", port).isTrue();
        }
        assertThat(LocalServers.askedByAnotherProgram(63353)).isFalse();
    }

    @Test
    void theServersOfTheTestsAreOutsideThatRange() throws Exception {
        MockWebServer server = LocalServers.mockWebServer();
        try (ServerSocket socket = LocalServers.listen()) {
            server.start();
            assertThat(LocalServers.askedByAnotherProgram(server.getPort())).isFalse();
            assertThat(LocalServers.askedByAnotherProgram(socket.getLocalPort())).isFalse();
        } finally {
            server.shutdown();
        }
    }

    @Test
    void aMockServerCannotBeStartedOnAPortOfTheTestsChoice() {
        MockWebServer server = LocalServers.mockWebServer();

        assertThatThrownBy(() -> server.start(63347)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("start it without a port");
    }
}
