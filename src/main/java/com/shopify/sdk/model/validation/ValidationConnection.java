package com.shopify.sdk.model.validation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ValidationConnection {
    private List<ValidationEdge> edges;
    private PageInfo pageInfo;
}
