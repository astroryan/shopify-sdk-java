package io.github.astroryan.commerce.starter.cafe24;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Instant;
import java.util.List;

/**
 * The Cafe24 app of the application, under {@code commerce.cafe24.*}. The mall is no property: one
 * app serves many malls, and each call names its mall with a {@code StoreRef}.
 *
 * @param enabled      {@code commerce.cafe24.enabled}: switches the Cafe24 beans on or off. Not set:
 *                     they are registered when the client ID or the client secret has a value
 * @param clientId     {@code commerce.cafe24.client-id}
 * @param clientSecret {@code commerce.cafe24.client-secret}
 * @param scopes       {@code commerce.cafe24.scopes}: the Admin scopes without the {@code mall.} prefix
 * @param redirectUri  {@code commerce.cafe24.redirect-uri}: the callback URL registered for the app
 * @param webhookKey   {@code commerce.cafe24.webhook-key}; without it no webhook is accepted. A key that is
 *                     set but blank stops the application: it would match a delivery with a blank key
 * @param frontApiKey  {@code commerce.cafe24.front-api-key}; optional
 * @param ordersSince  {@code commerce.cafe24.orders-since}: a moment before which no mall of the app has an
 *                     order ({@code 2019-03-01T00:00:00Z}); optional. An order list without {@code createdAfter}
 *                     stops there instead of counting back to 2003
 */
@ConfigurationProperties(prefix = "commerce.cafe24")
public record Cafe24Properties(Boolean enabled, String clientId, String clientSecret, List<String> scopes, String redirectUri,
                               String webhookKey, String frontApiKey, Instant ordersSince) {

    /** Without the secrets, which a log must not show. */
    @Override
    public String toString() {
        return "Cafe24Properties[clientId=" + clientId + ", scopes=" + scopes + ", redirectUri=" + redirectUri + "]";
    }
}
