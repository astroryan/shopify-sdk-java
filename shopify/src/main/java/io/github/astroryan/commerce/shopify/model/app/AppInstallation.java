package io.github.astroryan.commerce.shopify.model.app;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents an app installation in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppInstallation {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("app")
    private App app;

    @JsonProperty("accessScopes")
    private List<AccessScope> accessScopes;

    @JsonProperty("launchUrl")
    private String launchUrl;

    @JsonProperty("uninstallUrl")
    private String uninstallUrl;
}
