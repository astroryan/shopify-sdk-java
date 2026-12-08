package io.github.astroryan.commerce.shopify.model.validation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ValidationConnection {
    private List<ValidationEdge> edges;
    private PageInfo pageInfo;
}
