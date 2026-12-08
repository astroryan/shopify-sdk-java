package io.github.astroryan.commerce.shopify.model.inventory;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryItem {
    
    private String id;
    private String sku;
    
    @JsonProperty("created_at")
    @JsonAlias("createdAt")
    private Instant createdAt;
    
    @JsonProperty("updated_at")
    @JsonAlias("updatedAt")
    private Instant updatedAt;
    
    @JsonProperty("requires_shipping")
    @JsonAlias("requiresShipping")
    private Boolean requiresShipping;
    
    @JsonProperty("cost")
    private BigDecimal cost;
    
    // GraphQL counterpart of the REST `cost`
    @JsonProperty("unitCost")
    private MoneyV2 unitCost;
    
    @JsonProperty("country_code_of_origin")
    @JsonAlias("countryCodeOfOrigin")
    private String countryCodeOfOrigin;
    
    @JsonProperty("province_code_of_origin")
    @JsonAlias("provinceCodeOfOrigin")
    private String provinceCodeOfOrigin;
    
    @JsonProperty("harmonized_system_code")
    @JsonAlias("harmonizedSystemCode")
    private String harmonizedSystemCode;
    
    @JsonProperty("tracked")
    private Boolean tracked;
    
    @JsonProperty("country_harmonized_system_codes")
    private CountryHarmonizedSystemCode[] countryHarmonizedSystemCodes;
    
    @JsonProperty("duplicate_sku_count")
    @JsonAlias("duplicateSkuCount")
    private Integer duplicateSkuCount;
    
    public boolean isTracked() {
        return tracked != null && tracked;
    }
    
    public boolean requiresShipping() {
        return requiresShipping == null || requiresShipping;
    }
    
    public boolean hasCost() {
        return cost != null && cost.compareTo(BigDecimal.ZERO) > 0;
    }
    
    public boolean hasOriginInformation() {
        return countryCodeOfOrigin != null || provinceCodeOfOrigin != null;
    }
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CountryHarmonizedSystemCode {
        @JsonProperty("country_code")
        @JsonAlias("countryCode")
        private String countryCode;
        
        @JsonProperty("harmonized_system_code")
        @JsonAlias("harmonizedSystemCode")
        private String harmonizedSystemCode;
    }
}