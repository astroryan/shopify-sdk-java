package io.github.astroryan.commerce.starter.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * The switch and the limit of the webhook endpoint, {@code commerce.webhook.*}.
 */
@ConfigurationProperties(prefix = "commerce.webhook")
public class WebhookProperties {

    /**
     * Whether the application receives webhook deliveries at POST /webhooks/{platform key}, for
     * every platform that is active. Servlet applications only.
     */
    private boolean enabled;

    /**
     * The longest body of a delivery the endpoint reads. A longer one is answered with 413 before
     * it is in memory and before any verification, also when it is sent in chunks without a length.
     */
    private DataSize maxBodySize = DataSize.ofMegabytes(5);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public DataSize getMaxBodySize() {
        return maxBodySize;
    }

    public void setMaxBodySize(DataSize maxBodySize) {
        this.maxBodySize = maxBodySize;
    }
}
