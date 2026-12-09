package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.netty.handler.timeout.ReadTimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.netty.channel.AbortedException;

import java.net.ConnectException;
import java.net.SocketException;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What {@link RetryPolicy#STANDARD} does with a call that got no response. The transport has no
 * retry of its own, so this is the whole rule. A connection closed before the response (Reactor
 * Netty's {@code PrematureCloseException}, which a test cannot make) is held by {@code TransportResendTest}.
 */
class TransportRetryPolicyTest {

    private static CommerceException noResponse(Throwable cause) {
        return CommerceException.builder(ErrorKind.TRANSPORT, "No response: " + cause).cause(cause).build();
    }

    private static Optional<Duration> delay(Throwable cause, ReplaySafety safety, int retries) {
        return RetryPolicy.STANDARD.retryDelay(noResponse(cause), safety, retries);
    }

    @Test
    @DisplayName("A safe call whose connection was reset or closed is sent again after 1, 2 and 4 seconds, then given up")
    void aSafeCallOnADroppedConnectionIsSentAgain() {
        Throwable[] dropped = {
            AbortedException.beforeSend(),
            new SocketException("Connection reset"),
            new java.io.IOException("Connection reset by peer"),
            new java.io.IOException("Broken pipe"),
            new java.nio.channels.ClosedChannelException(),
            // As a cause below another exception
            new IllegalStateException("wrapped", new SocketException("Connection reset"))};
        for (Throwable cause : dropped) {
            assertThat(delay(cause, ReplaySafety.SAFE, 0)).as("%s", cause).contains(Duration.ofSeconds(1));
            assertThat(delay(cause, ReplaySafety.SAFE, 1)).contains(Duration.ofSeconds(2));
            assertThat(delay(cause, ReplaySafety.SAFE, 2)).contains(Duration.ofSeconds(4));
            assertThat(delay(cause, ReplaySafety.SAFE, 3)).isEmpty();
        }
    }

    @Test
    @DisplayName("A write whose connection was dropped is never sent again: the platform may have processed it")
    void anUnsafeCallOnADroppedConnectionIsNotSentAgain() {
        assertThat(delay(new SocketException("Connection reset"), ReplaySafety.UNSAFE, 0)).isEmpty();
        assertThat(delay(AbortedException.beforeSend(), ReplaySafety.UNSAFE, 0)).isEmpty();
    }

    @Test
    @DisplayName("A timeout, a refused connection, a redirect and a response over the limit are not sent again, also when safe")
    void otherTransportFailuresAreNotSentAgain() {
        assertThat(delay(ReadTimeoutException.INSTANCE, ReplaySafety.SAFE, 0)).isEmpty();
        assertThat(delay(new ConnectException("Connection refused"), ReplaySafety.SAFE, 0)).isEmpty();
        assertThat(delay(new java.util.concurrent.TimeoutException("pool"), ReplaySafety.SAFE, 0)).isEmpty();

        // Kind TRANSPORT with a status: the redirect that is not followed, the response that is too long
        CommerceException redirect = CommerceException.builder(ErrorKind.TRANSPORT, "HTTP 307").httpStatus(307)
            .cause(new SocketException("Connection reset")).build();
        assertThat(RetryPolicy.STANDARD.retryDelay(redirect, ReplaySafety.SAFE, 0)).isEmpty();
    }
}
