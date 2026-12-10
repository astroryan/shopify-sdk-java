package io.github.astroryan.commerce.starter;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * The outbound HTTP transport that the platforms of an application share, {@code commerce.http.*}.
 */
@ConfigurationProperties(prefix = "commerce.http")
public class CommerceHttpProperties {

    /**
     * The longest response body the SDK reads from a platform, counted after decompression. A
     * longer response fails the call with kind TRANSPORT. It applies to the runtime the starter
     * makes, not to a CommerceRuntime bean of the application.
     */
    private DataSize maxResponseSize = DataSize.ofMegabytes(64);

    public DataSize getMaxResponseSize() {
        return maxResponseSize;
    }

    public void setMaxResponseSize(DataSize maxResponseSize) {
        this.maxResponseSize = maxResponseSize;
    }
}
