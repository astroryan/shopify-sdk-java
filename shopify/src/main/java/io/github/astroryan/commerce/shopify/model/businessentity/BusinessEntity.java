package io.github.astroryan.commerce.shopify.model.businessentity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BusinessEntity {
    private String id;
    private String companyName;
    private JsonNode address;
    @Deprecated // Not a field of BusinessEntity in the Admin GraphQL API (2026-01 to 2026-10).
    private String primaryContactEmail;
    private String displayName;
}
