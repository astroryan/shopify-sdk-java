package io.github.astroryan.commerce.shopify.model.validation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class Validation {
    private String id;
    private String title;
    @Deprecated // Not a field of Validation in the Admin GraphQL API (2026-01 to 2026-10).
    private String merchantCode;
    @Deprecated // Not a field of Validation in the Admin GraphQL API (2026-01 to 2026-10).
    private String status;
    @Deprecated // Not a field of Validation in the Admin GraphQL API (2026-01 to 2026-10).
    private String appName;
    @Deprecated // Not a field of Validation in the Admin GraphQL API (2026-01 to 2026-10).
    private String functionId;
    private boolean blockOnFailure;
}
