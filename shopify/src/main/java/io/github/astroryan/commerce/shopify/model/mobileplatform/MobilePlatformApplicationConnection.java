package com.shopify.sdk.model.mobileplatform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MobilePlatformApplicationConnection {
    private List<MobilePlatformApplicationEdge> edges;
    private PageInfo pageInfo;
}
