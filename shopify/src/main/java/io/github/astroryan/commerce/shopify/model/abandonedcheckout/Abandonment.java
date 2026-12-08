package io.github.astroryan.commerce.shopify.model.abandonedcheckout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class Abandonment {
    private String id;
    private JsonNode abandonedCheckoutPayload;
    private String abandonmentType;
    private String createdAt;
}
