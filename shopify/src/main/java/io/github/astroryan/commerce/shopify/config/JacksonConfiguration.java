package io.github.astroryan.commerce.shopify.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Jackson configuration for Shopify SDK.
 *
 * This class builds the mapper that the SDK reads and writes Shopify JSON with. It is not a
 * Spring configuration and publishes no bean: {@code ShopifyAutoConfiguration} registers the
 * mapper under the qualifier {@link ShopifyObjectMapper}, and the {@code ObjectMapper} of the
 * application stays as the application configures it.
 */
public class JacksonConfiguration {

    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();

        // Register Java 8 time module
        mapper.registerModule(new JavaTimeModule());

        // No naming strategy: GraphQL DTOs use the field names (camelCase) and REST DTOs and
        // request classes name their snake_case properties themselves. A global snake_case
        // strategy left every GraphQL field without @JsonProperty empty.

        // Configure serialization features
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);

        // Configure deserialization features
        mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        mapper.enable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT);
        // Shopify adds enum values in new API versions; an unknown value must not fail the response
        mapper.enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL);

        return mapper;
    }
}
