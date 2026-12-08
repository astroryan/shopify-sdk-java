package io.github.astroryan.commerce.shopify.model.deliverypromise;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeliveryPromiseProvider {
    private String id;
    private boolean active;
    @Deprecated // Not a field of DeliveryPromiseProvider in the Admin GraphQL API (2026-01 to 2026-10).
    private String title;
}
