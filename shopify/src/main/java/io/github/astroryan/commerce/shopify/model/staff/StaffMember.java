package io.github.astroryan.commerce.shopify.model.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StaffMember {
    private String id;
    private String email;
    private String firstName;
    private String lastName;
    private boolean active;
    private boolean isShopOwner;
    private String locale;
    @Deprecated // Not a field of StaffMember in the Admin GraphQL API (2026-01 to 2026-10).
    private boolean accountOwner;
    private JsonNode avatar;
    @Deprecated // Not a field of StaffMember in the Admin GraphQL API (2026-01 to 2026-10).
    private List<String> permissions;
}
