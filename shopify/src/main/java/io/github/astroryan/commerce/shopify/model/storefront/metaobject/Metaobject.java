package io.github.astroryan.commerce.shopify.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontSeo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Storefront metaobject for custom content types.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Metaobject {

    @JsonProperty("id")
    private String id;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("type")
    private String type;

    @JsonProperty("fields")
    private List<MetaobjectField> fields;

    @JsonProperty("seo")
    private StorefrontSeo seo;

    @JsonProperty("updatedAt")
    private String updatedAt;

    @JsonProperty("onlineStoreUrl")
    private String onlineStoreUrl;
}
