package io.github.astroryan.commerce.shopify.model.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StaffMemberConnection {
    private List<StaffMemberEdge> edges;
    private PageInfo pageInfo;
}
