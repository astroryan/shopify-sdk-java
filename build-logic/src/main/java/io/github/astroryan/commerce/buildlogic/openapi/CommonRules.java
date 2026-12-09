package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** The rules every specification goes through. Each is idempotent. */
public final class CommonRules {

    /** Read by the API template: {@code SAFE} or {@code UNSAFE}, the constant of the core's ReplaySafety. */
    public static final String REPLAY_SAFETY = "x-commerce-replay-safety";

    private CommonRules() {
    }

    /** Copies the parameters declared on a path into each of its operations, so that one place holds them. */
    static void inlinePathParameters(ObjectNode spec) {
        for (Map.Entry<String, JsonNode> path : Specs.fields(spec.get("paths"))) {
            if (!(path.getValue() instanceof ObjectNode pathItem) || !(pathItem.get("parameters") instanceof ArrayNode shared)) {
                continue;
            }
            for (String method : Specs.METHODS) {
                if (pathItem.get(method) instanceof ObjectNode operation) {
                    Set<String> own = new HashSet<>();
                    Specs.elements(operation.get("parameters")).forEach(p -> own.add(parameterKey(p)));
                    ArrayNode merged = spec.arrayNode();
                    shared.forEach(p -> {
                        if (!own.contains(parameterKey(p))) {
                            merged.add(p.deepCopy());
                        }
                    });
                    merged.addAll(Specs.elements(operation.get("parameters")));
                    operation.set("parameters", merged);
                }
            }
            pathItem.remove("parameters");
        }
    }

    private static String parameterKey(JsonNode parameter) {
        return parameter.has("$ref")
                ? parameter.get("$ref").asText()
                : parameter.path("in").asText() + ":" + parameter.path("name").asText();
    }

    /**
     * Gives every operation without an {@code operationId} one made from method and path:
     * {@code GET /orders/{id}} becomes {@code getOrdersById}. Fails when two operations share an ID,
     * because request classes and schema names are derived from it.
     */
    static void addOperationIds(ObjectNode spec) {
        Map<String, String> owners = new LinkedHashMap<>();
        List<String> duplicates = new ArrayList<>();
        Specs.forEachOperation(spec, (path, method, operation) -> {
            String id = operation.path("operationId").asText("");
            if (id.isBlank()) {
                id = operationIdOf(method, path);
                operation.put("operationId", id);
            }
            String where = method.toUpperCase(Locale.ROOT) + " " + path;
            String other = owners.putIfAbsent(Specs.pascalCase(id).toLowerCase(Locale.ROOT), where);
            if (other != null) {
                duplicates.add("operationId '" + id + "' of " + where + " is also the ID of " + other);
            }
        });
        SpecException.throwIfAny("Duplicate operation IDs (set a different operationId in the platform's NormaliserRules;"
                + " the overrides are applied after this check)", duplicates);
    }

    static String operationIdOf(String method, String path) {
        StringBuilder id = new StringBuilder(method.toLowerCase(Locale.ROOT));
        for (String segment : path.split("/")) {
            if (segment.startsWith("{") && segment.endsWith("}")) {
                id.append("By").append(Specs.pascalCase(segment.substring(1, segment.length() - 1)));
            } else {
                id.append(Specs.pascalCase(segment.replaceFirst("\\.json$", "")));
            }
        }
        return id.toString();
    }

    /** Removes the header parameters with one of these names (case ignored) from every operation. */
    public static void removeHeaderParameters(ObjectNode spec, String... names) {
        Set<String> unwanted = new HashSet<>();
        for (String name : names) {
            unwanted.add(name.toLowerCase(Locale.ROOT));
        }
        Specs.forEachOperation(spec, (path, method, operation) -> {
            if (operation.get("parameters") instanceof ArrayNode parameters) {
                for (int i = parameters.size() - 1; i >= 0; i--) {
                    JsonNode parameter = resolveParameter(spec, parameters.get(i));
                    if ("header".equals(parameter.path("in").asText())
                            && unwanted.contains(parameter.path("name").asText().toLowerCase(Locale.ROOT))) {
                        parameters.remove(i);
                    }
                }
            }
        });
    }

    private static JsonNode resolveParameter(ObjectNode spec, JsonNode parameter) {
        String ref = parameter.path("$ref").asText("");
        String prefix = "#/components/parameters/";
        return ref.startsWith(prefix) ? spec.path("components").path("parameters").path(ref.substring(prefix.length())) : parameter;
    }

    /** Read by the API template: the {@code Content-Type} of a request body that is not {@code application/json}. */
    public static final String REQUEST_MEDIA_TYPE = "x-commerce-request-media-type";
    /** Read by the API template: the {@code Accept} of a success response that is not {@code application/json}. */
    public static final String RESPONSE_MEDIA_TYPE = "x-commerce-response-media-type";

    private static final String JSON = "application/json";

    /**
     * Leaves each request body and each success response with one media type: its JSON one, <b>under
     * the name the specification gives it</b>. {@code application/merge-patch+json} stays what it is,
     * and the operation is marked ({@link #REQUEST_MEDIA_TYPE}, {@link #RESPONSE_MEDIA_TYPE}) so that
     * the generated method sends it as {@code Content-Type} or {@code Accept}; only parameters such as
     * {@code ; charset=utf-8} are dropped. Media types that are not JSON are removed: the generated
     * client sends and reads JSON only, so a body without a JSON media type fails here instead of
     * producing a method that cannot work.
     *
     * <p>A body that offers several JSON media types fails too, unless they have the same schema and
     * one of them is {@code application/json}: which one to send is a choice the rules of the platform
     * make, not the first key of a map. Error responses lose a body the client cannot read silently:
     * no code is generated from them.
     */
    static void keepJsonBodies(ObjectNode spec) {
        List<String> defects = new ArrayList<>();
        Specs.forEachOperation(spec, (path, method, operation) -> {
            String where = method.toUpperCase(Locale.ROOT) + " " + path;
            String request = keepJson(operation.get("requestBody"), where + ": the request body", defects);
            mark(operation, REQUEST_MEDIA_TYPE, request);
            String successMediaType = null;
            for (Map.Entry<String, JsonNode> response : Specs.fields(operation.get("responses"))) {
                if (response.getKey().startsWith("2")) {
                    String kept = keepJson(response.getValue(), where + ": response " + response.getKey(), defects);
                    successMediaType = successMediaType == null || successMediaType.isEmpty() ? kept : successMediaType;
                } else if (keepJson(response.getValue(), null, null) == null && response.getValue() instanceof ObjectNode error) {
                    error.remove("content");
                }
            }
            mark(operation, RESPONSE_MEDIA_TYPE, successMediaType);
        });
        SpecException.throwIfAny("Bodies the generated client cannot handle (correct or remove the operation, or choose one"
                + " media type, in the platform's NormaliserRules; the overrides are applied after this check)", defects);
    }

    // Sets the marker for a JSON media type other than application/json, and removes a marker that no longer applies
    private static void mark(ObjectNode operation, String extension, String mediaType) {
        if (mediaType == null || mediaType.equals(JSON) || mediaType.isEmpty()) {
            operation.remove(extension);
        } else {
            operation.put(extension, mediaType);
        }
    }

    /**
     * @param what    how a defect names the body; null for an error response, which reports nothing
     * @param defects where a body without JSON, or with an ambiguous choice of it, is reported
     * @return the media type that was kept; the empty string for no body; null when nothing could be kept
     */
    private static String keepJson(JsonNode bodyOrResponse, String what, List<String> defects) {
        if (bodyOrResponse == null || !(bodyOrResponse.get("content") instanceof ObjectNode content) || content.isEmpty()) {
            return "";
        }
        // The JSON media types by their name without parameters, in the order of the specification
        Map<String, JsonNode> json = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> mediaType : Specs.fields(content)) {
            String name = mediaType.getKey().split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
            if (name.contains("json")) {
                JsonNode earlier = json.putIfAbsent(name, mediaType.getValue());
                if (earlier != null && !earlier.equals(mediaType.getValue())) {
                    json.put(name + " (declared twice, differently)", mediaType.getValue());
                }
            }
        }
        if (json.isEmpty()) {
            if (what != null) {
                defects.add(what + " has no JSON media type");
            }
            return null;
        }
        String chosen = json.keySet().iterator().next();
        if (json.size() > 1) {
            boolean sameSchema = json.values().stream().distinct().count() == 1;
            if (!sameSchema || !json.containsKey(JSON)) {
                if (what != null) {
                    defects.add(what + " offers several JSON media types " + json.keySet()
                            + ": keep the one the client is to send or read");
                }
                return null;
            }
            chosen = JSON;
        }
        JsonNode kept = json.get(chosen);
        content.removeAll();
        content.set(chosen, kept);
        return chosen;
    }

    /**
     * Fails when a schema refers to anything but a whole component schema, for example to
     * {@code #/components/schemas/Line/properties/sku}. The generator resolves only
     * {@code #/components/schemas/<Name>}; for any other reference it writes the type {@code Schema}, which
     * does not exist, and the mistake would show only when the generated sources are compiled.
     */
    static void refuseUnresolvableReferences(ObjectNode spec) {
        Set<String> unresolvable = new TreeSet<>();
        Specs.forEachSchema(spec, schema -> {
            if (schema.path("$ref").isTextual()) {
                String ref = schema.get("$ref").asText();
                if (!ref.startsWith(Specs.SCHEMA_REF_PREFIX) || ref.indexOf('/', Specs.SCHEMA_REF_PREFIX.length()) >= 0) {
                    unresolvable.add(ref);
                }
            }
        });
        SpecException.throwIfAny("References the generator cannot resolve (only #/components/schemas/<Name> is; replace"
                + " each by a copy of its target in the platform's NormaliserRules)", List.copyOf(unresolvable));
    }

    /** Marks reads as safe to send again; an override can mark a POST that only reads. */
    static void addReplaySafety(ObjectNode spec) {
        Specs.forEachOperation(spec, (path, method, operation) -> {
            if (!operation.has(REPLAY_SAFETY)) {
                operation.put(REPLAY_SAFETY, method.equals("get") || method.equals("head") ? "SAFE" : "UNSAFE");
            }
        });
    }

    /**
     * Removes {@code required} from every component schema that no request uses. Generated models have
     * no required field in any case; on request schemas the flag stays as documentation.
     */
    static void dropResponseRequired(ObjectNode spec) {
        JsonNode components = spec.path("components");
        Set<String> used = new HashSet<>();
        Deque<String> open = new ArrayDeque<>();
        List<JsonNode> requestSide = new ArrayList<>();
        Specs.fields(components.get("parameters")).forEach(e -> requestSide.add(e.getValue()));
        Specs.fields(components.get("requestBodies")).forEach(e -> requestSide.add(e.getValue()));
        Specs.forEachOperation(spec, (path, method, operation) -> {
            requestSide.add(operation.path("parameters"));
            requestSide.add(operation.path("requestBody"));
        });
        requestSide.forEach(node -> collectSchemaRefs(node, used, open));
        while (!open.isEmpty()) {
            collectSchemaRefs(components.path("schemas").path(open.pop()), used, open);
        }
        for (Map.Entry<String, JsonNode> schema : Specs.fields(components.get("schemas"))) {
            if (!used.contains(schema.getKey()) && schema.getValue() instanceof ObjectNode object) {
                object.remove("required");
            }
        }
    }

    private static void collectSchemaRefs(JsonNode node, Set<String> found, Deque<String> open) {
        if (node.isObject()) {
            String ref = node.path("$ref").asText("");
            if (ref.startsWith(Specs.SCHEMA_REF_PREFIX) && found.add(ref.substring(Specs.SCHEMA_REF_PREFIX.length()))) {
                open.push(ref.substring(Specs.SCHEMA_REF_PREFIX.length()));
            }
        }
        node.forEach(child -> collectSchemaRefs(child, found, open));
    }

    /** Read by the model template: the schema has a member that is {@code nullable}, which a request can send as an explicit null. */
    public static final String NULLABLE_MEMBERS = "x-commerce-nullable-members";

    /** Read by the model template: the property is declared {@code nullable}. */
    public static final String NULLABLE_MEMBER = "x-commerce-nullable";

    /**
     * Marks every property the specification declares {@code nullable}, and every component schema that
     * has one. The generated class of such a schema can tell a member that is absent from one that is to
     * be sent as {@code "key": null}. The marks, not the generator's own notion of "nullable" (which also
     * holds for a property without a type), decide where the class offers that.
     */
    static void markNullableMembers(ObjectNode spec) {
        for (Map.Entry<String, JsonNode> schema : Specs.fields(spec.path("components").get("schemas"))) {
            if (schema.getValue() instanceof ObjectNode object) {
                boolean nullable = false;
                for (Map.Entry<String, JsonNode> property : Specs.fields(object.get("properties"))) {
                    boolean declared = property.getValue().path("nullable").asBoolean(false);
                    if (property.getValue() instanceof ObjectNode member) {
                        if (declared) {
                            member.put(NULLABLE_MEMBER, true);
                        } else {
                            member.remove(NULLABLE_MEMBER);
                        }
                    }
                    nullable |= declared;
                }
                if (nullable) {
                    object.put(NULLABLE_MEMBERS, true);
                } else {
                    object.remove(NULLABLE_MEMBERS);
                }
            }
        }
    }

    /** Component schemas in name order, so that the normalised file does not depend on discovery order. */
    static void sortSchemas(ObjectNode spec) {
        if (spec.path("components").get("schemas") instanceof ObjectNode schemas) {
            Map<String, JsonNode> sorted = new TreeMap<>();
            schemas.properties().forEach(e -> sorted.put(e.getKey(), e.getValue()));
            schemas.removeAll();
            schemas.setAll(sorted);
        }
    }
}
