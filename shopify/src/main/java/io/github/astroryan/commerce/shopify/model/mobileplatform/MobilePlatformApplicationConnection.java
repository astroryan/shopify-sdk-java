package io.github.astroryan.commerce.shopify.model.mobileplatform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MobilePlatformApplicationConnection {
    private List<MobilePlatformApplicationEdge> edges;
    private PageInfo pageInfo;
}
