package io.github.astroryan.commerce.starter.shoplineasia;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * The credentials of one integration with SHOPLINE Asia ({@code *.shoplineapp.com}), as
 * {@code ShoplineAsiaApp} takes them. Only {@code user-agent} is always needed.
 *
 * <pre>
 * commerce.shopline-asia.user-agent=my-handle
 * commerce.shopline-asia.client-id=...            # an app of the Developer Center
 * commerce.shopline-asia.client-secret=...        # also signs the webhooks
 * commerce.shopline-asia.scopes=products,orders
 * commerce.shopline-asia.redirect-uri=https://app.example/oauth/callback
 * commerce.shopline-asia.application-id=...       # answers the webhook subscription handshake
 * </pre>
 */
@Data
@ConfigurationProperties(prefix = "commerce.shopline-asia")
public class ShoplineAsiaProperties {

    /**
     * Switches the SHOPLINE Asia beans on or off. Not set: they are registered when the user agent,
     * the client ID or the client secret has a value.
     */
    private Boolean enabled;

    /** The value of the User-Agent header the platform requires: the handle of the caller. */
    private String userAgent;

    private String clientId;

    private String clientSecret;

    /** Resource names such as products, orders. */
    private List<String> scopes = new ArrayList<>();

    private String redirectUri;

    /** The ID of the app in the Developer Center; not the client ID. */
    private String applicationId;

    /**
     * Only for an integration by staff token: the merchant whose webhooks arrive unsigned. Such
     * deliveries are accepted without any proof of origin.
     */
    private String unsignedWebhookMerchantId;

    /**
     * The time zone of the stores, such as Asia/Taipei, for the unified store information: the
     * platform's API names none. Not set: the store's time zone is null.
     */
    private ZoneId timeZone;
}
