package io.github.astroryan.commerce.shoplineasia;

import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The credentials of one integration with SHOPLINE Asia ({@code *.shoplineapp.com}; apps are made
 * at developers.shoplineapp.com). Only {@code userAgent} is always needed:
 *
 * <ul>
 *   <li>an integration that uses a staff token the merchant made in the admin needs nothing else;</li>
 *   <li>an app of the Developer Center adds the client ID and secret, and for the OAuth flow the
 *       scopes and the redirect URI;</li>
 *   <li>receiving webhooks needs the client secret (it signs them) and the application ID (it
 *       answers the subscription handshake).</li>
 * </ul>
 *
 * @param userAgent     the value of the {@code User-Agent} header the platform requires: the
 *                      handle of the caller
 * @param applicationId the ID of the app in the Developer Center (24 hexadecimal characters; it is
 *                      {@code application_id} in the payload of an app token), not the client ID
 * @param unsignedWebhookMerchantId set only for an integration by staff token: the merchant ID whose
 *                      webhooks arrive without a signature. Such deliveries are then accepted
 *                      <strong>without any proof of origin</strong>; keep the endpoint URL secret.
 * @param timeZone      the time zone of the stores this integration serves, for {@code storeInfo()}:
 *                      the platform's API has none. Null when it is not known; the unified
 *                      {@code StoreInfo.timeZone} is then null
 */
public record ShoplineAsiaApp(String userAgent, String clientId, String clientSecret, Set<String> scopes,
                              String redirectUri, String applicationId, String unsignedWebhookMerchantId,
                              ZoneId timeZone) {

    public ShoplineAsiaApp {
        if (userAgent == null || userAgent.isBlank()) {
            throw new IllegalArgumentException("userAgent must not be blank: SHOPLINE Asia requires the header");
        }
        scopes = scopes != null ? Set.copyOf(scopes) : Set.of();
    }

    public static Builder builder(String userAgent) {
        return new Builder(userAgent);
    }

    /** Never prints the secret. */
    @Override
    public String toString() {
        return "ShoplineAsiaApp[userAgent=" + userAgent + ", clientId=" + clientId + ", applicationId=" + applicationId + "]";
    }

    public static final class Builder {

        private final String userAgent;
        private String clientId;
        private String clientSecret;
        private Set<String> scopes = Set.of();
        private String redirectUri;
        private String applicationId;
        private String unsignedWebhookMerchantId;
        private ZoneId timeZone;

        private Builder(String userAgent) {
            this.userAgent = userAgent;
        }

        public Builder clientId(String clientId) {
            this.clientId = clientId;
            return this;
        }

        public Builder clientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
            return this;
        }

        /** Resource names such as {@code products}, {@code orders}; the platform has no read and write split. */
        public Builder scopes(String... scopes) {
            this.scopes = new LinkedHashSet<>(List.of(scopes));
            return this;
        }

        /** As entered in the app's API Keys page; it must not carry query parameters. */
        public Builder redirectUri(String redirectUri) {
            this.redirectUri = redirectUri;
            return this;
        }

        public Builder applicationId(String applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        /** See {@link ShoplineAsiaApp}: deliveries for this merchant are accepted unauthenticated. */
        public Builder unsignedWebhookMerchantId(String merchantId) {
            this.unsignedWebhookMerchantId = merchantId;
            return this;
        }

        /** The zone {@code storeInfo()} reports; without it the store has none, because the platform names none. */
        public Builder timeZone(ZoneId timeZone) {
            this.timeZone = timeZone;
            return this;
        }

        public ShoplineAsiaApp build() {
            return new ShoplineAsiaApp(userAgent, clientId, clientSecret, scopes, redirectUri, applicationId,
                unsignedWebhookMerchantId, timeZone);
        }
    }
}
