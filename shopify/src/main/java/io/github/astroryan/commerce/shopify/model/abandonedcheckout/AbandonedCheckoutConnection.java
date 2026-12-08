package io.github.astroryan.commerce.shopify.model.abandonedcheckout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AbandonedCheckoutConnection {
    private List<AbandonedCheckoutEdge> edges;
    private PageInfo pageInfo;
}
