package io.github.astroryan.commerce.shopify.model.mobileplatform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MobilePlatformApplicationEdge {
    private MobilePlatformApplication node;
    private String cursor;
}
