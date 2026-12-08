package com.shopify.sdk.model.staff;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StaffMemberConnection {
    private List<StaffMemberEdge> edges;
    private PageInfo pageInfo;
}
