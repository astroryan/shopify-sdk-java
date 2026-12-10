package io.github.astroryan.commerce.json;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings of the SDK's own mapper.
 */
class CommerceJsonTest {

    enum Status {
        ACTIVE,
        @JsonEnumDefaultValue UNKNOWN_TO_SDK
    }

    enum Plain {
        A
    }

    record Item(@JsonProperty("display_name") String displayName, Status status, Plain plain, BigDecimal price,
                Instant createdAt) {
    }

    private final ObjectMapper mapper = CommerceJson.mapper();

    @Test
    @DisplayName("Should ignore unknown properties and apply no naming strategy")
    void ignoresUnknownProperties() throws Exception {
        Item item = mapper.readValue("{\"display_name\":\"Shirt\",\"displayName\":\"wrong\",\"added_later\":{\"x\":1}}", Item.class);

        assertThat(item.displayName()).isEqualTo("Shirt");
    }

    @Test
    @DisplayName("Should read an unknown enum value as the default constant, so that it differs from an absent one")
    void readsUnknownEnumValueAsDefault() throws Exception {
        assertThat(mapper.readValue("{\"status\":\"ARCHIVED_IN_2027\"}", Item.class).status()).isEqualTo(Status.UNKNOWN_TO_SDK);
        assertThat(mapper.readValue("{\"status\":\"ACTIVE\"}", Item.class).status()).isEqualTo(Status.ACTIVE);
        assertThat(mapper.readValue("{}", Item.class).status()).isNull();
        // An enum without a default constant does not fail the response
        assertThat(mapper.readValue("{\"plain\":\"B\"}", Item.class).plain()).isNull();
    }

    @Test
    @DisplayName("Should read decimals as BigDecimal without losing digits")
    void readsDecimalsExactly() throws Exception {
        assertThat(mapper.readValue("{\"price\":39000.10}", Item.class).price()).isEqualTo(new BigDecimal("39000.10"));

        JsonNode tree = mapper.readTree("{\"price\":0.1234567890123456789}");
        assertThat(tree.get("price").decimalValue()).isEqualTo(new BigDecimal("0.1234567890123456789"));
    }

    @Test
    @DisplayName("Should read and write java.time values as ISO-8601 text")
    void supportsJavaTime() throws Exception {
        Item item = mapper.readValue("{\"createdAt\":\"2026-12-09T10:15:30Z\"}", Item.class);

        assertThat(item.createdAt()).isEqualTo(Instant.parse("2026-12-09T10:15:30Z"));
        assertThat(mapper.writeValueAsString(item)).isEqualTo("{\"createdAt\":\"2026-12-09T10:15:30Z\"}");
    }

    @Test
    @DisplayName("Should not write null fields of an object, and should write null values of a map")
    void writesNoNullFields() throws Exception {
        assertThat(mapper.writeValueAsString(new Item("Shirt", null, null, null, null)))
            .isEqualTo("{\"display_name\":\"Shirt\"}");

        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("title", "Shirt");
        variables.put("description", null);
        assertThat(mapper.writeValueAsString(variables)).isEqualTo("{\"title\":\"Shirt\",\"description\":null}");
    }

    @Test
    @DisplayName("Should build a new mapper on every call, so that no caller changes another's settings")
    void buildsNewMapper() {
        assertThat(CommerceJson.mapper()).isNotSameAs(CommerceJson.mapper());
    }
}
