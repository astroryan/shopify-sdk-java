package io.github.astroryan.commerce.webhook;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A webhook request is a snapshot of the delivery: nothing done to what it was made from, or to what it hands out, changes it. */
class WebhookRequestTest {

    @Test
    @DisplayName("The body is copied when the request is made and whenever it is handed out")
    void theBodyIsASnapshot() {
        byte[] arrived = "{\"id\":1}".getBytes(StandardCharsets.UTF_8);
        WebhookRequest request = new WebhookRequest(arrived, Map.of(), Map.of());

        // The servlet buffer is reused, and a verifier or a handler writes into what it was given
        Arrays.fill(arrived, (byte) 'x');
        Arrays.fill(request.body(), (byte) 'y');

        assertThat(new String(request.body(), StandardCharsets.UTF_8)).isEqualTo("{\"id\":1}");
        assertThat(request.body()).isNotSameAs(request.body());
    }

    @Test
    @DisplayName("Headers and query parameters cannot be changed after the request was made")
    void headersAndQueryAreSnapshots() {
        Map<String, List<String>> headers = new HashMap<>();
        headers.put("X-Topic", new ArrayList<>(List.of("orders/create")));
        Map<String, String> query = new HashMap<>(Map.of("sign", "abc"));
        WebhookRequest request = new WebhookRequest(null, headers, query);

        headers.get("X-Topic").set(0, "access_token/app_installation_token_create");
        headers.put("X-Extra", List.of("1"));
        query.put("sign", "forged");

        assertThat(request.header("x-topic")).isEqualTo("orders/create");
        assertThat(request.headers()).containsOnlyKeys("X-Topic");
        assertThat(request.query()).containsEntry("sign", "abc");
        assertThatThrownBy(() -> request.headers().put("X-Other", List.of("1"))).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> request.headers().get("X-Topic").add("2")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> request.query().put("a", "b")).isInstanceOf(UnsupportedOperationException.class);
        assertThat(request.body()).isEmpty();
    }
}
