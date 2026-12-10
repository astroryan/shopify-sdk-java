package io.github.astroryan.commerce.shopify.bulk;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

/**
 * Reads the result file of a bulk operation: JSONL, one object per line. An object of a nested
 * connection is a line of its own, after its parent, and names the parent in {@code __parentId}.
 * The file is read line by line, so its size does not matter.
 *
 * <pre>{@code
 * try (Stream<BulkJsonlReader.Line> lines = reader.lines(inputStreamOfTheResultUrl)) {
 *     lines.forEach(line -> {
 *         if (line.value() instanceof ProductVariant variant) { ... line.parentId() is the product ... }
 *     });
 * }
 * }</pre>
 */
public final class BulkJsonlReader {

    private static final String TYPES_PACKAGE = AdminQueries.class.getPackageName();
    private static final String GID_PREFIX = "gid://shopify/";

    private final ObjectMapper mapper;

    /** @param mapper the SDK's mapper: {@code runtime.mapper()} */
    public BulkJsonlReader(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** The lines of the file, read as the stream is consumed. Closing the stream closes the input. */
    public Stream<Line> lines(InputStream jsonl) {
        BufferedReader reader = new BufferedReader(new InputStreamReader(jsonl, StandardCharsets.UTF_8));
        return reader.lines().filter(text -> !text.isBlank()).map(this::line).onClose(() -> {
            try {
                reader.close();
            } catch (java.io.IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private Line line(String text) {
        try {
            return new Line(mapper.readTree(text), mapper);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException("A line of the bulk result is not JSON", e);
        }
    }

    /** One object of the result. */
    public static final class Line {

        private final JsonNode json;
        private final ObjectMapper mapper;

        private Line(JsonNode json, ObjectMapper mapper) {
            this.json = json;
            this.mapper = mapper;
        }

        public JsonNode json() {
            return json;
        }

        /** The object's {@code id}, or null when the query did not select it. */
        public String id() {
            return json.path("id").asText(null);
        }

        /** The {@code id} of the object this one belongs to, or null for an object of the top-level connection. */
        public String parentId() {
            return json.path("__parentId").asText(null);
        }

        /** The type name in the object's ID ({@code Product} of {@code gid://shopify/Product/1}), or null without an ID. */
        public String typeName() {
            String id = id();
            if (id == null || !id.startsWith(GID_PREFIX)) {
                return null;
            }
            int end = id.indexOf('/', GID_PREFIX.length());
            return end < 0 ? null : id.substring(GID_PREFIX.length(), end);
        }

        /** The object as the generated record of the type its ID names, or null when no such record exists. */
        public Object value() {
            String typeName = typeName();
            if (typeName == null || !typeName.chars().allMatch(Character::isLetterOrDigit)) {
                return null;
            }
            try {
                Class<?> type = Class.forName(TYPES_PACKAGE + "." + typeName);
                return type.isRecord() ? as(type) : null;
            } catch (ClassNotFoundException e) {
                return null;
            }
        }

        /** The object as a generated type that the caller names. */
        public <T> T as(Class<T> type) {
            try {
                return mapper.treeToValue(json, type);
            } catch (JsonProcessingException e) {
                throw new UncheckedIOException("A line of the bulk result cannot be read as " + type.getSimpleName(), e);
            }
        }
    }
}
