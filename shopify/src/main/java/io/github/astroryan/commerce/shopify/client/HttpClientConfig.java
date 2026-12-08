package io.github.astroryan.commerce.shopify.client;

import io.github.astroryan.commerce.http.HttpTransport;
import io.github.astroryan.commerce.http.ReactorNettyHttpTransport;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.model.common.ShopifyConstants;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The HTTP setup of the legacy Shopify clients: the core transport with its one connection pool,
 * the User-Agent and the API URLs.
 */
@Component
public class HttpClientConfig {

    private final ReactorNettyHttpTransport transport;
    private String defaultUserAgent;

    public HttpClientConfig() {
        // Built once and shared by every client: one connection pool for all requests
        Duration connectTimeout = isTestEnvironment() ? Duration.ofSeconds(5) : ReactorNettyHttpTransport.DEFAULT_CONNECT_TIMEOUT;
        Duration readTimeout = isTestEnvironment() ? Duration.ofSeconds(5) : ReactorNettyHttpTransport.DEFAULT_RESPONSE_TIMEOUT;
        this.transport = new ReactorNettyHttpTransport(connectTimeout, readTimeout);
    }

    /**
     * Gets the transport every legacy client sends its requests with.
     *
     * @return the shared transport
     */
    public HttpTransport getTransport() {
        return transport;
    }

    /**
     * Builds the User-Agent of requests made for the given context.
     *
     * @param context the Shopify configuration context
     * @return the configured prefix, if any, followed by the default User-Agent
     */
    public String buildUserAgent(ShopifyAuthContext context) {
        StringBuilder userAgent = new StringBuilder();

        if (context.getUserAgentPrefix() != null && !context.getUserAgentPrefix().trim().isEmpty()) {
            userAgent.append(context.getUserAgentPrefix()).append(" ");
        }

        userAgent.append(ShopifyConstants.DEFAULT_USER_AGENT);

        return userAgent.toString();
    }

    /**
     * Builds the base URL of Admin API requests.
     *
     * @param context the Shopify configuration context
     * @param shop the shop domain
     * @return the URL up to and including the API version
     */
    public String buildAdminApiUrl(ShopifyAuthContext context, String shop) {
        String protocol = isTestEnvironment() ? "http" : "https";
        return String.format("%s://%s/admin/api/%s", protocol, shop, context.getApiVersion().getVersion());
    }

    /**
     * Builds the base URL of Storefront API requests.
     *
     * @param context the Shopify configuration context
     * @param shop the shop domain
     * @return the URL up to and including the API version
     */
    public String buildStorefrontApiUrl(ShopifyAuthContext context, String shop) {
        String protocol = isTestEnvironment() ? "http" : "https";
        return String.format("%s://%s/api/%s", protocol, shop, context.getApiVersion().getVersion());
    }

    private boolean isTestEnvironment() {
        // Check if we're in a test environment
        String activeProfiles = System.getProperty("spring.profiles.active", "");
        return activeProfiles.contains("test") ||
               "false".equals(System.getProperty("shopify.use-ssl")) ||
               System.getProperty("test.mode") != null;
    }

    /**
     * Gets the default User-Agent string.
     *
     * @return the default User-Agent
     */
    public String getUserAgent() {
        if (defaultUserAgent == null) {
            defaultUserAgent = ShopifyConstants.DEFAULT_USER_AGENT;
        }
        return defaultUserAgent;
    }
}
