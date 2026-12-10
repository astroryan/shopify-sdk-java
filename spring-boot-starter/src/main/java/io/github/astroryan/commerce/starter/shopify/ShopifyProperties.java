package io.github.astroryan.commerce.starter.shopify;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * The credentials of the Shopify app, from {@code commerce.shopify.*}.
 */
@Data
@ConfigurationProperties(prefix = "commerce.shopify")
public class ShopifyProperties {

    /**
     * Switches the Shopify auto-configuration on or off. Not set: the beans are registered when
     * {@code commerce.shopify.client-id} or {@code commerce.shopify.client-secret} has a value.
     */
    private Boolean enabled;

    /**
     * The client ID of the app (formerly "API key").
     */
    private String clientId;

    /**
     * The client secret of the app (formerly "API secret key").
     */
    private String clientSecret;

    /**
     * The access scopes the app asks for in the authorization code flow.
     */
    private List<String> scopes = new ArrayList<>();

    /**
     * Where Shopify sends the merchant back in the authorization code flow. Not needed for an app
     * that only uses token exchange or the client credentials grant.
     */
    private URI redirectUri;

    /**
     * Whether the app and its stores belong to one organisation, so that tokens come from the
     * client credentials grant.
     */
    private boolean clientCredentials;

    /**
     * The secret to verify webhook deliveries with. Leave it empty for webhooks that the app
     * registers through the API: Shopify signs those with the client secret, which is then used.
     * Set it for webhooks created by hand in the Shopify admin, which carry a secret of their own.
     */
    private String webhookSecret;
}
