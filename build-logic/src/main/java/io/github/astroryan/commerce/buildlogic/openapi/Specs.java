package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Walks over an OpenAPI document held as a JSON tree. Used by the common rules and by platform rules. */
public final class Specs {

    static final List<String> METHODS = List.of("get", "put", "post", "delete", "options", "head", "patch", "trace");
    static final List<String> COMPOSITIONS = List.of("allOf", "oneOf", "anyOf");
    static final String SCHEMA_REF_PREFIX = "#/components/schemas/";

    private Specs() {
    }

    @FunctionalInterface
    public interface OperationAction {
        /** @param method lower case, as in the document */
        void accept(String path, String method, ObjectNode operation);
    }

    /** Calls the action for every operation, in document order. */
    public static void forEachOperation(ObjectNode spec, OperationAction action) {
        for (Map.Entry<String, JsonNode> path : fields(spec.get("paths"))) {
            for (String method : METHODS) {
                if (path.getValue().get(method) instanceof ObjectNode operation) {
                    action.accept(path.getKey(), method, operation);
                }
            }
        }
    }

    /**
     * Calls the action for every schema of the document: the component schemas, the schemas of parameters,
     * request bodies and responses, and every schema nested in one of those. A {@code $ref} is not followed.
     */
    public static void forEachSchema(ObjectNode spec, Consumer<ObjectNode> action) {
        JsonNode components = spec.path("components");
        fields(components.get("schemas")).forEach(e -> walkSchema(e.getValue(), action));
        fields(components.get("parameters")).forEach(e -> walkSchema(e.getValue().get("schema"), action));
        fields(components.get("requestBodies")).forEach(e -> walkContent(e.getValue(), action));
        fields(components.get("responses")).forEach(e -> walkContent(e.getValue(), action));
        forEachOperation(spec, (path, method, operation) -> {
            elements(operation.get("parameters")).forEach(p -> walkSchema(p.get("schema"), action));
            walkContent(operation.get("requestBody"), action);
            fields(operation.get("responses")).forEach(e -> walkContent(e.getValue(), action));
        });
    }

    private static void walkContent(JsonNode bodyOrResponse, Consumer<ObjectNode> action) {
        if (bodyOrResponse != null) {
            fields(bodyOrResponse.get("content")).forEach(e -> walkSchema(e.getValue().get("schema"), action));
        }
    }

    private static void walkSchema(JsonNode node, Consumer<ObjectNode> action) {
        if (!(node instanceof ObjectNode schema)) {
            return;
        }
        action.accept(schema);
        fields(schema.get("properties")).forEach(e -> walkSchema(e.getValue(), action));
        walkSchema(schema.get("items"), action);
        walkSchema(schema.get("additionalProperties"), action);
        for (String composition : COMPOSITIONS) {
            elements(schema.get(composition)).forEach(member -> walkSchema(member, action));
        }
    }

    /** The fields of an object node, in document order; empty when the node is missing or not an object. */
    public static List<Map.Entry<String, JsonNode>> fields(JsonNode node) {
        List<Map.Entry<String, JsonNode>> result = new ArrayList<>();
        if (node instanceof ObjectNode object) {
            result.addAll(object.properties());
        }
        return result;
    }

    /** The elements of an array node; empty when the node is missing or not an array. */
    public static List<JsonNode> elements(JsonNode node) {
        List<JsonNode> result = new ArrayList<>();
        if (node instanceof ArrayNode array) {
            array.forEach(result::add);
        }
        return result;
    }

    /** {@code create-a-product}, {@code shop_no} and {@code lineItems} become CreateAProduct, ShopNo, LineItems. */
    public static String pascalCase(String text) {
        StringBuilder result = new StringBuilder();
        boolean upperNext = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean letterOrDigit = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
            if (!letterOrDigit) {
                upperNext = true;
            } else {
                result.append(upperNext ? Character.toUpperCase(c) : c);
                upperNext = false;
            }
        }
        return result.toString();
    }
}
