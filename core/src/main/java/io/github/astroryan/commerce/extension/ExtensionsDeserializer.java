package io.github.astroryan.commerce.extension;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import io.github.astroryan.commerce.api.standin.Platform;

import java.io.IOException;
import java.util.Map;

/**
 * Reads extensions: the key is the platform, and the class comes from the platform module's
 * {@link ExtensionTypes} for the entity interface of the property. A platform without a declared
 * class gives an {@link OpaqueExtension}.
 */
final class ExtensionsDeserializer extends JsonDeserializer<Extensions<?>> implements ContextualDeserializer {

    private final Class<?> entityType;

    ExtensionsDeserializer() {
        this(PlatformExtension.class);
    }

    private ExtensionsDeserializer(Class<?> entityType) {
        this.entityType = entityType;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property) {
        JavaType type = property != null ? property.getType() : ctxt.getContextualType();
        if (type != null && type.containedTypeCount() == 1) {
            return new ExtensionsDeserializer(type.containedType(0).getRawClass());
        }
        return this;
    }

    @Override
    public Extensions<?> deserialize(JsonParser parser, DeserializationContext ctxt) throws IOException {
        JsonNode tree = ctxt.readTree(parser);
        if (!tree.isObject()) {
            return ctxt.reportInputMismatch(Extensions.class, "extensions must be an object keyed by platform");
        }
        Extensions<PlatformExtension> extensions = Extensions.none();
        for (Map.Entry<String, JsonNode> field : tree.properties()) {
            Platform platform = platform(field.getKey());
            if (platform == null) {
                return ctxt.reportInputMismatch(Extensions.class, "unknown platform key '%s'", field.getKey());
            }
            Class<? extends PlatformExtension> type = ExtensionRegistry.find(platform, entityType);
            extensions = extensions.with(type == null
                    ? new OpaqueExtension(platform, field.getValue())
                    : ctxt.readTreeAsValue(field.getValue(), type));
        }
        return extensions;
    }

    private static Platform platform(String key) {
        for (Platform platform : Platform.values()) {
            if (platform.key().equals(key)) {
                return platform;
            }
        }
        return null;
    }
}
