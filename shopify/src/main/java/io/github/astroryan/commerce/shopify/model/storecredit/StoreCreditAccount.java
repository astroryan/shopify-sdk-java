package io.github.astroryan.commerce.shopify.model.storecredit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StoreCreditAccount {
    private String id;
    private JsonNode balance;
    @Deprecated // Not a field of StoreCreditAccount in the Admin GraphQL API (2026-01 to 2026-10).
    private JsonNode customer;
    private String createdAt;
    @Deprecated // Not a field of StoreCreditAccount in the Admin GraphQL API (2026-01 to 2026-10).
    private String updatedAt;
}
