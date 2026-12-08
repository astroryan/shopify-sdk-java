package io.github.astroryan.commerce.shopify.model.taxonomy;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class TaxonomyCategory {
    private String id;
    private String fullName;
    private String name;
    private int level;
    private boolean isRoot;
    private boolean isLeaf;
    private String parentId;
}
