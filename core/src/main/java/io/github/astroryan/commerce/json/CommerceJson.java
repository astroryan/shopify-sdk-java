package io.github.astroryan.commerce.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Builds the JSON mapper the SDK reads and writes with. The SDK owns this mapper: it is never
 * the application's mapper, and the application's settings never reach it.
 */
public final class CommerceJson {

    private CommerceJson() {
    }

    /**
     * A new mapper with the SDK's settings:
     * <ul>
     *   <li>unknown properties are ignored;</li>
     *   <li>{@code java.time} types are supported and written as ISO-8601 text;</li>
     *   <li>a null property of an object is not written, so an input never clears a field by
     *       accident. A null value in a {@code Map} is written, which is how a raw call sends an
     *       explicit null;</li>
     *   <li>decimals are read as {@code BigDecimal};</li>
     *   <li>an unknown enum value is read as the enum's {@code @JsonEnumDefaultValue} constant, and
     *       as null only when the enum has none.</li>
     * </ul>
     * No naming strategy is set: classes name their properties themselves.
     */
    public static ObjectMapper mapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
        mapper.setDefaultPropertyInclusion(
            JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, JsonInclude.Include.ALWAYS));
        mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        mapper.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        mapper.enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE);
        mapper.enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL);
        return mapper;
    }
}
