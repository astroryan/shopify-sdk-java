package io.github.astroryan.commerce.shopify.model.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StaffMemberEdge {
    private StaffMember node;
    private String cursor;
}
