package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

/**
 * A specification shaped like SHOPLINE global's file (report 11, section 3): every schema inline, kebab-case
 * operation IDs, 63 tags, {@code Authorization} and {@code Content-Type} as header parameters of every
 * operation, {@code link} and {@code traceId} response headers, 401 and 429 bodies, paths ending in
 * {@code .json}. Five operations per resource; the resource object is repeated inline in four of them.
 */
final class ScaleSpec {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final List<String> TYPES = List.of("string", "integer", "boolean", "number", "string");

    private ScaleSpec() {
    }

    static ObjectNode withOperations(int count) {
        ObjectNode spec = JSON.objectNode();
        spec.put("openapi", "3.0.0");
        spec.putObject("info").put("title", "").put("version", "v20260901");
        ObjectNode paths = spec.putObject("paths");
        spec.putObject("components").putObject("securitySchemes").putObject("Authorization").put("type", "http").put("scheme", "bearer");
        int added = 0;
        for (int i = 0; added < count; i++) {
            String name = "resource_" + i;
            String tag = "Group " + (i % 63);
            ObjectNode collection = paths.putObject("/" + name + "/" + name + ".json");
            ObjectNode single = paths.putObject("/" + name + "/{id}.json");
            String[] kinds = {"list", "create", "get", "update", "delete"};
            for (int k = 0; k < kinds.length && added < count; k++, added++) {
                String kind = kinds[k];
                ObjectNode operation = JSON.objectNode();
                operation.put("operationId", kind + "-" + name.replace('_', '-'));
                operation.putArray("tags").add(tag);
                operation.put("summary", kind + " " + name);
                ArrayNode parameters = operation.putArray("parameters");
                parameters.add(parameter("Authorization", "header", "string")).add(parameter("Content-Type", "header", "string"));
                ObjectNode ok = operation.putObject("responses").putObject("200").put("description", "OK");
                ok.putObject("headers").<ObjectNode>set("link", header()).set("traceId", header());
                operation.withObjectProperty("responses").set("401", error("Unauthorized"));
                operation.withObjectProperty("responses").set("429", error("Too many requests"));
                switch (kind) {
                    case "list" -> {
                        parameters.add(parameter("limit", "query", "integer")).add(parameter("page_info", "query", "string"))
                                .add(parameter("since_id", "query", "string")).add(parameter("fields", "query", "string"));
                        parameters.addObject().put("name", "status").put("in", "query")
                                .putObject("schema").put("type", "string").putArray("enum").add("active").add("archived").add("draft");
                        body(ok, wrap(name + "s", JSON.objectNode().put("type", "array").set("items", resource(i, true))));
                        collection.set("get", operation);
                    }
                    case "create" -> {
                        body(operation.putObject("requestBody"), wrap(name, resource(i, false)));
                        body(ok, wrap(name, resource(i, true)));
                        collection.set("post", operation);
                    }
                    case "get" -> {
                        parameters.add(parameter("id", "path", "string"));
                        body(ok, wrap(name, resource(i, true)));
                        single.set("get", operation);
                    }
                    case "update" -> {
                        parameters.add(parameter("id", "path", "string"));
                        body(operation.putObject("requestBody"), wrap(name, resource(i, false)));
                        body(ok, wrap(name, resource(i, true)));
                        single.set("put", operation);
                    }
                    default -> {
                        parameters.add(parameter("id", "path", "string"));
                        single.set("delete", operation);
                    }
                }
            }
            if (single.isEmpty()) {
                paths.remove("/" + name + "/{id}.json");
            }
        }
        return spec;
    }

    /** 24 scalar fields (4 of them only this resource has), an image, an enum, and variants with option values. */
    private static ObjectNode resource(int index, boolean response) {
        ObjectNode properties = JSON.objectNode();
        if (response) {
            properties.putObject("id").put("type", "string");
            properties.putObject("created_at").put("type", "string").put("format", "date-time");
            properties.putObject("updated_at").put("type", "string").put("format", "date-time");
        }
        for (int f = 0; f < 20; f++) {
            properties.putObject("field_" + f).put("type", TYPES.get(f % TYPES.size())).put("description", "Field " + f);
        }
        for (int f = 0; f < 4; f++) {
            properties.putObject("resource_" + index + "_field_" + f).put("type", "string");
        }
        properties.putObject("status").put("type", "string").putArray("enum").add("active").add("archived").add("draft");
        properties.set("image", object("alt", "src", "width", "height"));
        ObjectNode variant = object("sku", "barcode", "price", "compare_at_price", "inventory_quantity", "weight", "weight_unit", "position");
        variant.withObjectProperty("properties").putObject("option_values").put("type", "array").set("items", object("name", "value"));
        properties.putObject("variants").put("type", "array").set("items", variant);
        ObjectNode schema = JSON.objectNode().put("type", "object");
        schema.set("properties", properties);
        return schema;
    }

    private static ObjectNode object(String... fields) {
        ObjectNode schema = JSON.objectNode().put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        for (String field : fields) {
            properties.putObject(field).put("type", "string");
        }
        return schema;
    }

    private static ObjectNode wrap(String property, JsonNode schema) {
        ObjectNode wrapper = JSON.objectNode().put("type", "object");
        wrapper.putObject("properties").set(property, schema);
        return wrapper;
    }

    private static void body(ObjectNode bodyOrResponse, ObjectNode schema) {
        bodyOrResponse.putObject("content").putObject("application/json").set("schema", schema);
    }

    private static ObjectNode parameter(String name, String in, String type) {
        ObjectNode parameter = JSON.objectNode().put("name", name).put("in", in).put("required", !in.equals("query"));
        parameter.putObject("schema").put("type", type);
        return parameter;
    }

    private static ObjectNode header() {
        ObjectNode header = JSON.objectNode();
        header.putObject("schema").put("type", "string");
        return header;
    }

    private static ObjectNode error(String description) {
        ObjectNode response = JSON.objectNode().put("description", description);
        body(response, object("errors"));
        return response;
    }
}
