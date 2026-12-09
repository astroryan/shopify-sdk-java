package io.github.astroryan.commerce.starter.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The switch of the webhook endpoint, {@code commerce.webhook.*}.
 */
@ConfigurationProperties(prefix = "commerce.webhook")
public class WebhookProperties {

    /**
     * Whether the application receives webhook deliveries at POST /webhooks/{platform key}, for
     * every platform that is active. Servlet applications only.
     */
    private boolean enabled;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
