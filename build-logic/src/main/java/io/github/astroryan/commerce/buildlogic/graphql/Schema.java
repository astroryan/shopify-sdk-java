package io.github.astroryan.commerce.buildlogic.graphql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A GraphQL schema as an introspection result describes it. */
final class Schema {

    /** A type reference: a named type, or a {@code LIST} or {@code NON_NULL} wrapper of another reference. */
    record TypeRef(String kind, String name, TypeRef ofType) {

        boolean nonNull() {
            return kind.equals("NON_NULL");
        }

        boolean list() {
            return kind.equals("LIST") || (nonNull() && ofType.list());
        }

        /** The reference without an outer {@code NON_NULL}. */
        TypeRef nullable() {
            return nonNull() ? ofType : this;
        }

        /** The name of the innermost type. */
        String named() {
            return ofType != null ? ofType.named() : name;
        }

        /** As GraphQL writes it: {@code [ID!]!}. */
        String graphQl() {
            return switch (kind) {
                case "NON_NULL" -> ofType.graphQl() + "!";
                case "LIST" -> "[" + ofType.graphQl() + "]";
                default -> name;
            };
        }
    }

    /** A field, an argument, an input field or an enum value. */
    record Member(String name, TypeRef type, List<Member> args, String defaultValue, boolean deprecated,
                  String deprecationReason, String description) {

        /** An argument or input field that the platform requires. */
        boolean required() {
            return type.nonNull() && defaultValue == null;
        }

        Member arg(String name) {
            return args.stream().filter(arg -> arg.name().equals(name)).findFirst().orElse(null);
        }
    }

    record Type(String kind, String name, List<Member> fields, List<Member> inputFields, List<Member> enumValues,
                List<String> interfaces, List<String> possibleTypes, boolean oneOf) {

        Member field(String name) {
            return fields.stream().filter(field -> field.name().equals(name)).findFirst().orElse(null);
        }
    }

    record Directive(String name, List<String> locations, List<Member> args) {
    }

    final Map<String, Type> types = new LinkedHashMap<>();
    final Map<String, Directive> directives = new LinkedHashMap<>();
    final String queryType;
    final String mutationType;

    private Schema(JsonNode schema) {
        queryType = schema.path("queryType").path("name").asText(null);
        mutationType = schema.path("mutationType").path("name").asText(null);
        for (JsonNode type : schema.path("types")) {
            String name = type.path("name").asText();
            if (!name.startsWith("__")) {
                types.put(name, new Type(type.path("kind").asText(), name, members(type.path("fields")),
                        members(type.path("inputFields")), members(type.path("enumValues")), names(type.path("interfaces")),
                        names(type.path("possibleTypes")), type.path("isOneOf").asBoolean(false)));
            }
        }
        for (JsonNode directive : schema.path("directives")) {
            List<String> locations = new ArrayList<>();
            directive.path("locations").forEach(location -> locations.add(location.asText()));
            directives.put(directive.path("name").asText(),
                    new Directive(directive.path("name").asText(), locations, members(directive.path("args"))));
        }
        if (queryType == null || !types.containsKey(queryType)) {
            throw new IllegalArgumentException("The file is not an introspection result: it has no query type");
        }
    }

    /** Reads {@code {"data": {"__schema": ...}}} or {@code {"__schema": ...}}. */
    static Schema read(File file) {
        try {
            JsonNode root = new ObjectMapper().readTree(file);
            JsonNode schema = root.path("data").has("__schema") ? root.path("data").path("__schema") : root.path("__schema");
            return new Schema(schema);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Type type(TypeRef ref) {
        return types.get(ref.named());
    }

    private static List<Member> members(JsonNode nodes) {
        List<Member> members = new ArrayList<>();
        for (JsonNode node : nodes) {
            members.add(new Member(node.path("name").asText(), node.has("type") ? ref(node.path("type")) : null,
                    members(node.path("args")), node.path("defaultValue").asText(null), node.path("isDeprecated").asBoolean(false),
                    node.path("deprecationReason").asText(null), node.path("description").asText(null)));
        }
        return members;
    }

    private static TypeRef ref(JsonNode node) {
        JsonNode ofType = node.path("ofType");
        return new TypeRef(node.path("kind").asText(), node.path("name").asText(null),
                ofType.isObject() ? ref(ofType) : null);
    }

    private static List<String> names(JsonNode nodes) {
        List<String> names = new ArrayList<>();
        nodes.forEach(node -> names.add(node.path("name").asText()));
        return names;
    }
}
