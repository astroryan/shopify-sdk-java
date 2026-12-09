package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Moves every inline schema that becomes a Java type (an object with properties, a composition, a string
 * enum) to {@code components.schemas}, and merges the moved schemas that are structurally identical.
 *
 * <p>Names: {@code <Operation>Body} for a request body ({@code <Name>Body} for a request body component, unless
 * its name ends in {@code Body} already), {@code <Operation>Response} for the first success
 * response and {@code <Operation>Response<code>} for the others, {@code <Operation><Parameter>} for a
 * parameter, {@code <Parent><Property>} for a property, and {@code Item} or {@code Value} appended for the
 * elements of an array or map. A name that is taken by a different schema gets the suffix 2, 3, ...
 *
 * <p>Two schemas are identical when type, format, enum values, property names and the schemas of the
 * properties, items and composition members are equal. Descriptions, examples and {@code required} do
 * not count. Of a group of identical schemas the one that was already named in the specification stays;
 * without one, the shortest name stays, the first in alphabetical order among equally short ones. Schemas
 * that were named in the specification are never merged with each other.
 */
final class SchemaHoister {

    private static final List<String> STRUCTURE = List.of("$ref", "type", "format", "enum");

    private final ObjectNode spec;
    private final ObjectNode schemas;
    private final Set<String> moved = new LinkedHashSet<>();

    private SchemaHoister(ObjectNode spec) {
        this.spec = spec;
        this.schemas = spec.withObjectProperty("components").withObjectProperty("schemas");
    }

    static void hoist(ObjectNode spec) {
        SchemaHoister hoister = new SchemaHoister(spec);
        hoister.moveInlineSchemas();
        hoister.mergeIdentical();
    }

    private void moveInlineSchemas() {
        for (String name : Specs.fields(schemas).stream().map(Map.Entry::getKey).toList()) {
            moveChildren((ObjectNode) schemas.get(name), name);
        }
        JsonNode components = spec.path("components");
        Specs.fields(components.get("parameters")).forEach(e -> move(e.getValue(), "schema", Specs.pascalCase(e.getKey())));
        Specs.fields(components.get("requestBodies")).forEach(e -> {
            // A component that is already named CreateProductBody does not become CreateProductBodyBody
            String name = Specs.pascalCase(e.getKey());
            moveContent(e.getValue(), name.endsWith("Body") ? name : name + "Body");
        });
        Specs.fields(components.get("responses")).forEach(e -> moveContent(e.getValue(), Specs.pascalCase(e.getKey()) + "Response"));
        Specs.forEachOperation(spec, (path, method, operation) -> {
            String base = Specs.pascalCase(operation.path("operationId").asText());
            for (JsonNode parameter : Specs.elements(operation.get("parameters"))) {
                move(parameter, "schema", base + Specs.pascalCase(parameter.path("name").asText()));
            }
            moveContent(operation.get("requestBody"), base + "Body");
            String main = mainResponse(operation.get("responses"));
            for (Map.Entry<String, JsonNode> response : Specs.fields(operation.get("responses"))) {
                String suffix = response.getKey().equals(main) ? "" : Specs.pascalCase(response.getKey());
                moveContent(response.getValue(), base + "Response" + suffix);
            }
        });
    }

    /** The response the generated method returns: the lowest 2xx code. */
    private static String mainResponse(JsonNode responses) {
        return Specs.fields(responses).stream().map(Map.Entry::getKey)
                .filter(code -> code.startsWith("2")).min(Comparator.naturalOrder()).orElse(null);
    }

    private void moveContent(JsonNode bodyOrResponse, String name) {
        if (bodyOrResponse != null) {
            Specs.fields(bodyOrResponse.get("content")).forEach(e -> move(e.getValue(), "schema", name));
        }
    }

    /** Replaces the inline schema at {@code holder[field]} with a reference, deepest schemas first. */
    private void move(JsonNode holder, String field, String name) {
        if (!(holder instanceof ObjectNode object) || !(object.get(field) instanceof ObjectNode schema) || schema.has("$ref")) {
            return;
        }
        if (becomesType(schema)) {
            moveChildren(schema, name);
            object.set(field, reference(register(name, schema)));
        } else {
            // an array or a map is not a type of its own: only its elements can be
            moveChildren(schema, name);
        }
    }

    private void moveChildren(ObjectNode schema, String name) {
        if (schema.get("properties") instanceof ObjectNode properties) {
            for (Map.Entry<String, JsonNode> property : Specs.fields(properties)) {
                move(properties, property.getKey(), name + Specs.pascalCase(property.getKey()));
            }
        }
        move(schema, "items", name + "Item");
        move(schema, "additionalProperties", name + "Value");
        for (String composition : Specs.COMPOSITIONS) {
            // a member stays where it is (the generator flattens it); the objects inside it get names
            for (JsonNode member : Specs.elements(schema.get(composition))) {
                if (member instanceof ObjectNode inline && !inline.has("$ref")) {
                    moveChildren(inline, name);
                }
            }
        }
    }

    private static boolean becomesType(ObjectNode schema) {
        if (schema.get("properties") instanceof ObjectNode properties && !properties.isEmpty()) {
            return true;
        }
        if (Specs.COMPOSITIONS.stream().anyMatch(schema::has)) {
            return true;
        }
        return schema.get("enum") instanceof ArrayNode && "string".equals(schema.path("type").asText());
    }

    private String register(String wanted, ObjectNode schema) {
        String base = wanted.isEmpty() || !Character.isLetter(wanted.charAt(0)) ? "Schema" + wanted : wanted;
        String structure = structure(schema);
        for (int n = 1; ; n++) {
            String name = n == 1 ? base : base + n;
            JsonNode existing = schemas.get(name);
            if (existing == null) {
                schemas.set(name, schema);
                moved.add(name);
                return name;
            }
            if (structure(existing).equals(structure)) {
                return name;
            }
        }
    }

    private void mergeIdentical() {
        boolean merged = true;
        while (merged) {
            Map<String, List<String>> groups = new TreeMap<>();
            for (Map.Entry<String, JsonNode> schema : Specs.fields(schemas)) {
                groups.computeIfAbsent(structure(schema.getValue()), k -> new ArrayList<>()).add(schema.getKey());
            }
            Map<String, String> renames = new HashMap<>();
            for (List<String> group : groups.values()) {
                if (group.size() < 2) {
                    continue;
                }
                Comparator<String> order = Comparator.<String, Boolean>comparing(moved::contains)
                        .thenComparing(String::length).thenComparing(Comparator.naturalOrder());
                String kept = group.stream().min(order).orElseThrow();
                ObjectNode keptSchema = (ObjectNode) schemas.get(kept);
                for (String name : group.stream().sorted().toList()) {
                    if (!name.equals(kept) && moved.contains(name)) {
                        if (!keptSchema.has("required") && schemas.get(name).has("required")) {
                            keptSchema.set("required", schemas.get(name).get("required"));
                        }
                        renames.put(Specs.SCHEMA_REF_PREFIX + name, Specs.SCHEMA_REF_PREFIX + kept);
                        schemas.remove(name);
                        moved.remove(name);
                    }
                }
            }
            merged = !renames.isEmpty();
            if (merged) {
                renameReferences(spec, renames);
            }
        }
    }

    private static void renameReferences(JsonNode node, Map<String, String> renames) {
        if (node instanceof ObjectNode object && object.path("$ref").isTextual()) {
            String target = renames.get(object.get("$ref").asText());
            if (target != null) {
                object.put("$ref", target);
            }
        }
        node.forEach(child -> renameReferences(child, renames));
    }

    private static ObjectNode reference(String name) {
        return JsonNodeFactory.instance.objectNode().put("$ref", Specs.SCHEMA_REF_PREFIX + name);
    }

    /** The part of a schema that decides the generated class, with keys in a fixed order. */
    private static String structure(JsonNode node) {
        return structureOf(node).toString();
    }

    private static JsonNode structureOf(JsonNode node) {
        if (!(node instanceof ObjectNode schema)) {
            return node;
        }
        ObjectNode result = JsonNodeFactory.instance.objectNode();
        for (String key : STRUCTURE) {
            if (schema.has(key)) {
                result.set(key, schema.get(key));
            }
        }
        if (schema.get("properties") instanceof ObjectNode properties) {
            ObjectNode sorted = result.putObject("properties");
            Map<String, JsonNode> byName = new TreeMap<>();
            properties.properties().forEach(e -> byName.put(e.getKey(), e.getValue()));
            byName.forEach((name, property) -> sorted.set(name, structureOf(property)));
        }
        if (schema.has("items")) {
            result.set("items", structureOf(schema.get("items")));
        }
        if (schema.has("additionalProperties")) {
            result.set("additionalProperties", structureOf(schema.get("additionalProperties")));
        }
        for (String composition : Specs.COMPOSITIONS) {
            if (schema.get(composition) instanceof ArrayNode members) {
                ArrayNode copies = result.putArray(composition);
                members.forEach(member -> copies.add(structureOf(member)));
            }
        }
        return result;
    }
}
