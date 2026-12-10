package io.github.astroryan.commerce.extension;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;

/** Writes extensions as an object keyed by platform. */
final class ExtensionsSerializer extends JsonSerializer<Extensions<?>> {

    @Override
    public void serialize(Extensions<?> value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        gen.writeStartObject();
        for (PlatformExtension extension : value.all()) {
            gen.writeFieldName(extension.platform().key());
            if (extension instanceof OpaqueExtension opaque) {
                gen.writeTree(opaque.json());
            } else {
                serializers.defaultSerializeValue(extension, gen);
            }
        }
        gen.writeEndObject();
    }
}
