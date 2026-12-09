package io.github.astroryan.commerce.buildlogic.graphql;

import io.github.astroryan.commerce.buildlogic.graphql.Schema.Member;
import io.github.astroryan.commerce.buildlogic.graphql.Schema.Type;
import io.github.astroryan.commerce.buildlogic.graphql.Schema.TypeRef;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes the Java client of one GraphQL schema: a record per object type, a sealed interface per
 * interface and union, an enum per enum, a record with a builder per input type, a selection class
 * inside every type that has fields, and one operation per field of the query and mutation types.
 * The output depends only on the schema and the options, so two runs give the same files.
 */
final class ClientGenerator {

    /**
     * @param packageName            the package of all generated classes of this client
     * @param clientName             the prefix of the operation classes: {@code Admin} gives {@code AdminQueries}
     * @param scalars                the Java type of custom scalars by GraphQL name; the others are {@code String}
     * @param idempotencyDirective   a field directive with a {@code key} argument; a mutation whose description
     *                               names it gets a method that sends it. Null for none
     * @param idempotencyKeyArgument the name of the argument or input field that holds an idempotency key. Null for none
     * @param userErrorInterface     the interface of the error objects a mutation payload returns. Null for none
     */
    record Options(String packageName, String clientName, Map<String, String> scalars,
                   String idempotencyDirective, String idempotencyKeyArgument, String userErrorInterface) {
    }

    /**
     * The package of the core that holds {@code Selection}, {@code Arguments}, {@code Operation} and
     * {@code Connection}, which every generated client is built on.
     */
    static final String RUNTIME_PACKAGE = "io.github.astroryan.commerce.graphql";

    record Result(int types, int queries, int mutations, int files) {
    }

    private static final Set<String> KEYWORDS = Set.of("abstract", "assert", "boolean", "break", "byte", "case", "catch",
            "char", "class", "const", "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally",
            "float", "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native", "new",
            "package", "private", "protected", "public", "return", "short", "static", "strictfp", "super", "switch",
            "synchronized", "this", "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false",
            "null", "_");
    private static final Set<String> OBJECT_METHODS = Set.of("clone", "finalize", "getClass", "hashCode", "notify",
            "notifyAll", "toString", "wait", "equals");
    // Names that the generated members of each kind of class must not take
    private static final Set<String> DATA_RESERVED = Set.of("raw", "typename", "builder", "sentAsNull", "explicitNulls");
    private static final Set<String> SELECTION_RESERVED = Set.of("typename", "scalars", "selectedFields");
    private static final Set<String> BUILDER_RESERVED = Set.of("build", "sentAsNull");
    private static final Set<String> OPERATION_RESERVED = Set.of("operationName", "mutation", "replaySafe", "pageable",
            "selection", "arguments", "userErrorFields", "request", "read", "select");
    // Simple names the generated code uses for other classes
    private static final Set<String> RESERVED_TYPES = Set.of("String", "Integer", "Double", "Boolean", "Object", "Override",
            "Deprecated", "Record", "List", "Consumer", "Connection", "Selection", "Unknown", "Builder", "Shape", "JsonNode",
            "JsonCreator", "JsonEnumDefaultValue", "JsonFormat", "JsonIgnoreProperties", "JsonInclude", "JsonProperty",
            "JsonSubTypes", "JsonTypeInfo");
    private static final Map<String, String> BUILT_IN_SCALARS = Map.of("String", "String", "ID", "String",
            "Int", "Integer", "Float", "Double", "Boolean", "Boolean");
    static final String UNKNOWN_ENUM_VALUE = "UNKNOWN_TO_SDK";

    private final Schema schema;
    private final Options options;
    private final Path directory;
    /** Connection types with exactly the fields edges, nodes and pageInfo: name to the name of the node type. */
    private final Map<String, String> connections = new HashMap<>();
    /** Types that get no class: the root types, the connections above and their edge types. */
    private final Set<String> skipped = new HashSet<>();
    /** The interfaces and unions of each object type. */
    private final Map<String, List<String>> abstractTypes = new HashMap<>();
    private int files;

    private ClientGenerator(Schema schema, Options options, Path outputDirectory) {
        this.schema = schema;
        this.options = options;
        this.directory = outputDirectory.resolve(options.packageName().replace('.', '/'));
    }

    static Result generate(Schema schema, Options options, Path outputDirectory) {
        try {
            return new ClientGenerator(schema, options, outputDirectory).run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Result run() throws IOException {
        analyse();
        Files.createDirectories(directory);
        int types = 0;
        for (Type type : schema.types.values()) {
            if (skipped.contains(type.name()) || type.kind().equals("SCALAR")) {
                continue;
            }
            switch (type.kind()) {
                case "OBJECT" -> object(type);
                case "INTERFACE", "UNION" -> abstractType(type);
                case "ENUM" -> enumType(type);
                case "INPUT_OBJECT" -> input(type);
                default -> throw new IllegalArgumentException("Unknown kind " + type.kind() + " of type " + type.name());
            }
            types++;
        }
        int queries = operations(schema.types.get(schema.queryType), false);
        int mutations = schema.mutationType == null ? 0 : operations(schema.types.get(schema.mutationType), true);
        return new Result(types, queries, mutations, files);
    }

    private void analyse() {
        skipped.add(schema.queryType);
        if (schema.mutationType != null) {
            skipped.add(schema.mutationType);
        }
        Set<String> roots = Set.copyOf(skipped);
        for (Type type : schema.types.values()) {
            // A field that returns a root type (a payload's "query" field) is left out: the root types have no class
            type.fields().removeIf(field -> roots.contains(field.type().named()) && !roots.contains(type.name()));
            if (type.kind().equals("OBJECT") && type.name().endsWith("Connection") && !skipped.contains(type.name())
                    && type.fields().stream().map(Member::name).collect(Collectors.toSet()).equals(Set.of("edges", "nodes", "pageInfo"))
                    && type.field("nodes").type().list()
                    && !Set.of("SCALAR", "ENUM").contains(schema.type(type.field("nodes").type()).kind())) {
                connections.put(type.name(), type.field("nodes").type().named());
            }
            if (type.kind().equals("UNION")) {
                type.possibleTypes().forEach(member -> abstractTypes.computeIfAbsent(member, key -> new ArrayList<>()).add(type.name()));
            }
            if (type.kind().equals("OBJECT")) {
                abstractTypes.computeIfAbsent(type.name(), key -> new ArrayList<>()).addAll(0, type.interfaces());
            }
        }
        skipped.addAll(connections.keySet());
        // An edge type goes with its connection, unless something else refers to it
        Map<String, Set<String>> referrers = new HashMap<>();
        for (Type type : schema.types.values()) {
            for (Member field : type.fields()) {
                referrers.computeIfAbsent(field.type().named(), key -> new HashSet<>()).add(type.name());
            }
        }
        for (String connection : connections.keySet()) {
            String edge = schema.types.get(connection).field("edges").type().named();
            if (connections.keySet().containsAll(referrers.getOrDefault(edge, Set.of()))) {
                skipped.add(edge);
            }
        }
        Set<String> taken = new HashSet<>(RESERVED_TYPES);
        taken.add(options.clientName() + "Queries");
        taken.add(options.clientName() + "Mutations");
        for (Type type : schema.types.values()) {
            if (!skipped.contains(type.name()) && !type.kind().equals("SCALAR") && taken.contains(type.name())) {
                throw new IllegalArgumentException("The schema type " + type.name()
                        + " has a name that the generated code uses itself; the generator must learn to rename it");
            }
        }
    }

    // ---- types -------------------------------------------------------------------------------------------------

    private void object(Type type) throws IOException {
        Out out = start();
        List<String> implemented = abstractTypes.getOrDefault(type.name(), List.of());
        out.line("/** The GraphQL type {@code " + type.name() + "}. */");
        out.line("@JsonIgnoreProperties(ignoreUnknown = true)");
        if (!implemented.isEmpty()) {
            // Read by its own name when it is the declared type; the interfaces' type information does not apply
            out.line("@JsonTypeInfo(use = JsonTypeInfo.Id.NONE)");
        }
        out.line("public record " + type.name() + "(");
        components(out, type.fields(), false);
        out.line("        )" + (implemented.isEmpty() ? "" : " implements " + String.join(", ", implemented)) + " {");
        out.line("");
        redactedToString(out, "    ");
        out.line("");
        selection(out, type, false, "public static final ");
        out.line("}");
        write(type.name(), out);
    }

    private void components(Out out, List<Member> members, boolean input) {
        for (int i = 0; i < members.size(); i++) {
            Member member = members.get(i);
            String javaType = javaType(member.type());
            // An input has one more component after its fields
            out.line("        " + (member.deprecated() ? "@Deprecated " : "") + "@JsonProperty(\"" + member.name() + "\") "
                    + (input && javaType.equals("java.math.BigDecimal") ? "@JsonFormat(shape = JsonFormat.Shape.STRING) " : "")
                    + javaType + " " + name(member.name(), DATA_RESERVED) + (input || i < members.size() - 1 ? "," : ""));
        }
    }

    // A record prints the values of its components by default: a token, a password, an address
    private static void redactedToString(Out out, String indent) {
        out.line(indent + "/** The name of the type and the names of the fields that are set, never a value. */");
        out.line(indent + "@Override");
        out.line(indent + "public String toString() {");
        out.line(indent + "    return " + RUNTIME_PACKAGE + ".GeneratedRecords.describe(this);");
        out.line(indent + "}");
    }

    private void abstractType(Type type) throws IOException {
        Out out = start();
        String name = type.name();
        List<String> permitted = new ArrayList<>(type.possibleTypes());
        for (Type other : schema.types.values()) {
            if (other.kind().equals("INTERFACE") && other.interfaces().contains(name)) {
                permitted.add(other.name());
            }
        }
        permitted.add(name + ".Unknown");
        out.line("/** The GraphQL " + type.kind().toLowerCase() + " {@code " + name + "}. */");
        out.line("@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = \"__typename\", defaultImpl = " + name
                + ".Unknown.class, visible = true)");
        out.line("@JsonSubTypes({");
        for (String member : type.possibleTypes()) {
            out.line("        @JsonSubTypes.Type(value = " + member + ".class, name = \"" + member + "\"),");
        }
        out.line("        })");
        out.line("public sealed interface " + name
                + (type.interfaces().isEmpty() ? "" : " extends " + String.join(", ", type.interfaces()))
                + " permits " + String.join(", ", permitted) + " {");
        for (Member field : type.fields()) {
            out.line("");
            out.line("    " + (field.deprecated() ? "@Deprecated " : "") + javaType(field.type()) + " "
                    + name(field.name(), DATA_RESERVED) + "();");
        }
        out.line("");
        out.line("    /** A member of {@code " + name + "} that this version of the SDK does not know; {@link #raw()} is what was sent. */");
        out.line("    record Unknown(JsonNode raw) implements " + name + " {");
        out.line("");
        out.line("        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)");
        out.line("        public Unknown {");
        out.line("        }");
        out.line("");
        out.line("        /** The name of the type as it was sent, or null. */");
        out.line("        public String typename() {");
        out.line("            return raw.path(\"__typename\").asText(null);");
        out.line("        }");
        out.line("");
        redactedToString(out, "        ");
        for (Member field : type.fields()) {
            out.line("");
            out.line("        @Override");
            out.line("        public " + javaType(field.type()) + " " + name(field.name(), DATA_RESERVED) + "() {");
            out.line("            return null;");
            out.line("        }");
        }
        out.line("    }");
        out.line("");
        selection(out, type, true, "final ");
        out.line("}");
        write(name, out);
    }

    private void enumType(Type type) throws IOException {
        Out out = start();
        out.line("/** The GraphQL enum {@code " + type.name() + "}. */");
        out.line("public enum " + type.name() + " {");
        for (Member value : type.enumValues()) {
            if (value.name().equals(UNKNOWN_ENUM_VALUE) || KEYWORDS.contains(value.name())) {
                throw new IllegalArgumentException("The enum value " + type.name() + "." + value.name() + " cannot be a Java constant");
            }
            deprecation(out, "    ", value);
            out.line("    " + value.name() + ",");
        }
        out.line("    /** A value that this version of the SDK does not know. */");
        out.line("    @JsonEnumDefaultValue");
        out.line("    " + UNKNOWN_ENUM_VALUE);
        out.line("}");
        write(type.name(), out);
    }

    private void input(Type type) throws IOException {
        Out out = start();
        String name = type.name();
        List<Member> nullable = type.inputFields().stream().filter(field -> !field.type().nonNull()).toList();
        out.line("/**");
        out.line(" * The GraphQL input type {@code " + name + "}." + (type.oneOf()
                ? " Exactly one field must be set: an input with none or with several is refused when it is made." : ""));
        out.line(" * A field that is not set is not sent. A field that must be on the wire as {@code null} is named in");
        out.line(" * {@code sentAsNull}: {@code builder().sentAsNull(\"field\")}.");
        out.line(" *");
        out.line(" * @param sentAsNull the GraphQL names of the fields to send as an explicit null; null for none");
        out.line(" */");
        out.line("@JsonInclude(JsonInclude.Include.NON_NULL)");
        out.line("public record " + name + "(");
        components(out, type.inputFields(), true);
        out.line("        @com.fasterxml.jackson.annotation.JsonIgnore java.util.Set<String> sentAsNull) {");
        out.line("");
        out.line("    private static final java.util.Set<String> NULLABLE_FIELDS = java.util.Set.of("
                + nullable.stream().map(field -> "\"" + field.name() + "\"").collect(Collectors.joining(", ")) + ");");
        out.line("");
        out.line("    public " + name + " {");
        out.line("        sentAsNull = sentAsNull == null ? java.util.Set.of() : java.util.Set.copyOf(sentAsNull);");
        out.line("        if (!NULLABLE_FIELDS.containsAll(sentAsNull)) {");
        out.line("            throw new IllegalArgumentException(\"" + name + ": only \" + NULLABLE_FIELDS"
                + " + \" can be sent as null, not \" + sentAsNull);");
        out.line("        }");
        for (Member field : nullable) {
            out.line("        if (" + name(field.name(), DATA_RESERVED) + " != null && sentAsNull.contains(\"" + field.name() + "\")) {");
            out.line("            throw new IllegalArgumentException(\"" + name + "." + field.name() + " has a value and is also to be sent as null\");");
            out.line("        }");
        }
        if (type.oneOf()) {
            out.line("        int set = " + type.inputFields().stream()
                    .map(field -> "(" + name(field.name(), DATA_RESERVED) + " != null ? 1 : 0)").collect(Collectors.joining(" + ")) + ";");
            out.line("        if (set != 1 || !sentAsNull.isEmpty()) {");
            out.line("            throw new IllegalArgumentException(\"Exactly one field of " + name + " must be set, and none to null: \""
                    + " + set + \" are set\" + (sentAsNull.isEmpty() ? \"\" : \" and \" + sentAsNull + \" are sent as null\"));");
            out.line("        }");
        }
        out.line("    }");
        out.line("");
        out.line("    // \"field\": null for each field that is sent as an explicit null, after the fields that have a value");
        out.line("    @com.fasterxml.jackson.annotation.JsonAnyGetter");
        out.line("    @JsonInclude(value = JsonInclude.Include.ALWAYS, content = JsonInclude.Include.ALWAYS)");
        out.line("    java.util.Map<String, Object> explicitNulls() {");
        out.line("        return " + RUNTIME_PACKAGE + ".GeneratedRecords.nulls(sentAsNull);");
        out.line("    }");
        out.line("");
        redactedToString(out, "    ");
        out.line("");
        out.line("    public static Builder builder() {");
        out.line("        return new Builder();");
        out.line("    }");
        out.line("");
        out.line("    public static final class Builder {");
        out.line("");
        for (Member field : type.inputFields()) {
            out.line("        private " + javaType(field.type()) + " " + name(field.name(), DATA_RESERVED) + ";");
        }
        out.line("        private final java.util.Set<String> sentAsNull = new java.util.LinkedHashSet<>();");
        out.line("");
        out.line("        private Builder() {");
        out.line("        }");
        out.line("");
        out.line("        /**");
        out.line("         * Sends a field as an explicit {@code null}: its key is in the request with the value null. For a field");
        out.line("         * the platform wants present even when it has no value.");
        out.line("         *");
        out.line("         * @param graphQlField the name of the field in the schema; it must be a field that may be null");
        out.line("         */");
        out.line("        public Builder sentAsNull(String graphQlField) {");
        out.line("            if (!NULLABLE_FIELDS.contains(graphQlField)) {");
        out.line("                throw new IllegalArgumentException(\"" + name + " has no nullable field \" + graphQlField + \": \" + NULLABLE_FIELDS);");
        out.line("            }");
        out.line("            sentAsNull.add(graphQlField);");
        out.line("            return this;");
        out.line("        }");
        for (Member field : type.inputFields()) {
            String component = name(field.name(), DATA_RESERVED);
            out.line("");
            deprecation(out, "        ", field);
            out.line("        public Builder " + name(field.name(), BUILDER_RESERVED) + "(" + javaType(field.type()) + " " + component + ") {");
            out.line("            this." + component + " = " + component + ";");
            out.line("            return this;");
            out.line("        }");
        }
        out.line("");
        out.line("        /** @throws IllegalArgumentException when the input is not one the schema allows"
                + (type.oneOf() ? ": not exactly one field is set" : "") + " */");
        out.line("        public " + name + " build() {");
        out.line("            return new " + name + "(" + type.inputFields().stream()
                .map(field -> name(field.name(), DATA_RESERVED) + ", ").collect(Collectors.joining()) + "sentAsNull);");
        out.line("        }");
        out.line("    }");
        out.line("}");
        write(name, out);
    }

    // ---- selections --------------------------------------------------------------------------------------------

    private void selection(Out out, Type type, boolean abstractType, String modifiers) {
        String base = RUNTIME_PACKAGE;
        out.line("    /** The fields to select on {@code " + type.name() + "}. */");
        out.line("    " + modifiers + "class Selection extends " + base + ".Selection<Selection> {");
        out.line("");
        out.line("        public Selection() {");
        out.line("            super(" + abstractType + ");");
        out.line("        }");
        out.line("");
        StringBuilder scalars = new StringBuilder("this");
        for (Member field : type.fields()) {
            String kind = schema.type(field.type()).kind();
            if ((kind.equals("SCALAR") || kind.equals("ENUM")) && !field.deprecated() && field.args().stream().noneMatch(Member::required)) {
                scalars.append('.').append(name(field.name(), SELECTION_RESERVED)).append("()");
            }
        }
        out.line("        @Override");
        out.line("        public Selection scalars() {");
        out.line("            return " + scalars + ";");
        out.line("        }");
        List<Member> withOptional = new ArrayList<>();
        for (Member field : type.fields()) {
            if (fieldMethods(out, type, field)) {
                withOptional.add(field);
            }
        }
        for (String member : type.possibleTypes()) {
            out.line("");
            out.line("        /** Selects fields that only {@code " + member + "} has. */");
            out.line("        public Selection on" + member + "(Consumer<" + member + ".Selection> selection) {");
            out.line("            return $on(\"" + member + "\", new " + member + ".Selection(), selection);");
            out.line("        }");
        }
        for (Member field : withOptional) {
            String arguments = capitalise(field.name()) + "Arguments";
            out.line("");
            out.line("        /** The optional arguments of {@code " + type.name() + "." + field.name() + "}. */");
            out.line("        public static final class " + arguments + " extends " + base + ".Arguments<" + arguments + "> {");
            for (Member argument : optionalArguments(field)) {
                String parameter = name(argument.name(), Set.of());
                out.line("");
                deprecation(out, "            ", argument);
                out.line("            public " + arguments + " " + parameter + "(" + javaType(argument.type()) + " " + parameter + ") {");
                out.line("                return $set(\"" + argument.name() + "\", \"" + argument.type().graphQl() + "\", " + parameter + ");");
                out.line("            }");
            }
            out.line("        }");
        }
        out.line("    }");
    }

    /** Writes the methods that select one field. Returns whether the field has optional arguments. */
    private boolean fieldMethods(Out out, Type owner, Member field) {
        Type target = schema.type(field.type());
        boolean connection = connections.containsKey(target.name());
        boolean composite = !target.kind().equals("SCALAR") && !target.kind().equals("ENUM");
        String selected = connection ? connections.get(target.name()) : target.name();
        String method = name(field.name(), SELECTION_RESERVED);
        List<Member> optional = optionalArguments(field);

        List<Member> positional = new ArrayList<>();
        if (connection && field.arg("first") != null) {
            positional.add(field.arg("first"));
        }
        field.args().stream().filter(argument -> argument.required() && !positional.contains(argument)).forEach(positional::add);
        Set<String> argumentNames = field.args().stream().map(Member::name).collect(Collectors.toSet());
        String argumentsParameter = free("arguments", argumentNames);
        String selectionParameter = free(connection ? "nodes" : "selection", argumentNames);

        for (boolean withOptional : optional.isEmpty() ? new boolean[] {false} : new boolean[] {false, true}) {
            List<String> parameters = new ArrayList<>();
            StringBuilder triples = new StringBuilder();
            for (Member argument : positional) {
                boolean first = connection && argument.name().equals("first");
                parameters.add((first ? "int" : javaType(argument.type())) + " " + name(argument.name(), Set.of()));
                triples.append(", \"").append(argument.name()).append("\", \"").append(argument.type().graphQl()).append("\", ")
                        .append(name(argument.name(), Set.of()));
            }
            String optionalValues = "null";
            if (withOptional) {
                String arguments = capitalise(field.name()) + "Arguments";
                parameters.add("Consumer<" + arguments + "> " + argumentsParameter);
                optionalValues = "$accept(new " + arguments + "(), " + argumentsParameter + ")";
            }
            String arguments = triples.length() == 0 && !withOptional ? (connection ? "$arguments(null)" : "null")
                    : "$arguments(" + optionalValues + triples + ")";
            if (composite) {
                parameters.add("Consumer<" + selected + ".Selection> " + selectionParameter);
            }
            out.line("");
            deprecation(out, "        ", field);
            out.line("        public Selection " + method + "(" + String.join(", ", parameters) + ") {");
            if (connection) {
                out.line("            return $connection(\"" + field.name() + "\", " + arguments + ", new " + selected + ".Selection(), " + selectionParameter + ");");
            } else if (composite) {
                out.line("            return $field(\"" + field.name() + "\", " + arguments + ", new " + selected + ".Selection(), " + selectionParameter + ");");
            } else {
                out.line("            return $field(\"" + field.name() + "\", " + arguments + ");");
            }
            out.line("        }");
        }
        return !optional.isEmpty();
    }

    /**
     * The arguments a caller may set. A connection is read forwards: {@code first} is a parameter of the
     * selecting method, so {@code last} and {@code before} are left out.
     */
    private List<Member> optionalArguments(Member field) {
        boolean connection = connections.containsKey(field.type().named()) && field.arg("first") != null;
        return field.args().stream()
                .filter(argument -> !argument.required())
                .filter(argument -> !connection || !Set.of("first", "last", "before").contains(argument.name()))
                .toList();
    }

    // ---- operations --------------------------------------------------------------------------------------------

    private int operations(Type root, boolean mutation) throws IOException {
        Out out = start();
        String className = options.clientName() + (mutation ? "Mutations" : "Queries");
        String what = mutation ? "mutation" : "query";
        out.line("/** One method per " + what + " of the schema. */");
        out.line("public final class " + className + " {");
        out.line("");
        out.line("    private " + className + "() {");
        out.line("    }");
        if (mutation) {
            idempotencyFields(out, root);
        }
        for (Member field : root.fields()) {
            operation(out, field, mutation);
        }
        out.line("}");
        write(className, out);
        return root.fields().size();
    }

    private void operation(Out out, Member field, boolean mutation) {
        Type target = schema.type(field.type());
        boolean connection = connections.containsKey(target.name());
        boolean composite = !target.kind().equals("SCALAR") && !target.kind().equals("ENUM");
        String selected = connection ? connections.get(target.name()) : target.name();
        String element = composite ? selected : javaType(new TypeRef(target.kind(), target.name(), null));
        if (field.type().nullable().list() && field.type().nullable().ofType().nullable().list()) {
            throw new IllegalArgumentException("The root field " + field.name() + " returns a list of lists, which is not supported");
        }
        String shape = connection ? "CONNECTION" : field.type().list() ? "LIST" : "ONE";
        String result = connection ? "Connection<" + element + ">" : field.type().list() ? "List<" + element + ">" : element;

        String name = capitalise(field.name()) + (mutation ? "Mutation" : "Query");
        while (schema.types.containsKey(name) || RESERVED_TYPES.contains(name)) {
            name += "Operation";
        }
        List<Member> required = field.args().stream().filter(Member::required).toList();
        String parameters = required.stream().map(argument -> javaType(argument.type()) + " " + name(argument.name(), Set.of()))
                .collect(Collectors.joining(", "));
        String values = required.stream().map(argument -> name(argument.name(), Set.of())).collect(Collectors.joining(", "));
        String what = (mutation ? "mutation" : "query") + " {@code " + field.name() + "}";

        out.line("");
        out.line("    /** The " + what + "." + (field.deprecated() ? " @deprecated " + doc(field.deprecationReason()) : "") + " */");
        if (field.deprecated()) {
            out.line("    @Deprecated");
        }
        out.line("    public static " + name + " " + name(field.name(), Set.of()) + "(" + parameters + ") {");
        out.line("        return new " + name + "(" + values + ");");
        out.line("    }");
        out.line("");
        out.line("    /** The " + what + " with its optional arguments and its selection. */");
        out.line("    public static final class " + name + " extends " + RUNTIME_PACKAGE + ".Operation<" + result + "> {");
        out.line("");
        out.line("        private " + name + "(" + parameters + ") {");
        out.line("            super(" + mutation + ", \"" + field.name() + "\", " + element + ".class, Shape." + shape + ", "
                + (composite ? "new " + selected + ".Selection().scalars()" : "null") + ");");
        for (Member argument : required) {
            out.line("            $argument(\"" + argument.name() + "\", \"" + argument.type().graphQl() + "\", " + name(argument.name(), Set.of()) + ");");
            String key = key(argument);
            if (key != null) {
                out.line("            $key(" + key + ");");
            }
        }
        if (connection && field.arg("first") != null && field.arg("first").type().graphQl().equals("Int")
                && field.arg("after") != null && field.arg("after").type().graphQl().equals("String")) {
            out.line("            $pageable();");
        }
        if (mutation && options.userErrorInterface() != null && target.kind().equals("OBJECT")) {
            userErrors(out, target);
        }
        out.line("        }");
        if (composite) {
            out.line("");
            out.line("        /** Replaces the selection; without it the scalar fields of the result are selected. */");
            out.line("        public " + name + " select(Consumer<" + selected + ".Selection> selection) {");
            out.line("            $select(new " + selected + ".Selection(), selection);");
            out.line("            return this;");
            out.line("        }");
        }
        Set<String> reserved = new HashSet<>(OPERATION_RESERVED);
        String directive = options.idempotencyDirective();
        if (mutation && supportsIdempotencyDirective(field)) {
            reserved.add(directive);
            out.line("");
            out.line("        /** Sends {@code @" + directive + "(key: ...)}: with a key the mutation may be sent again when its outcome is unknown. */");
            out.line("        public " + name + " " + directive + "(String key) {");
            out.line("            $key(\"" + directive + "\", key);");
            out.line("            return this;");
            out.line("        }");
        }
        for (Member argument : field.args()) {
            if (argument.required()) {
                continue;
            }
            String parameter = name(argument.name(), Set.of());
            out.line("");
            deprecation(out, "        ", argument);
            out.line("        public " + name + " " + name(argument.name(), reserved) + "(" + javaType(argument.type()) + " " + parameter + ") {");
            out.line("            $argument(\"" + argument.name() + "\", \"" + argument.type().graphQl() + "\", " + parameter + ");");
            String key = key(argument);
            if (key != null) {
                out.line("            $key(" + key + ");");
            }
            out.line("            return this;");
            out.line("        }");
        }
        out.line("    }");
    }

    /** Whether the schema documents the idempotency directive for this mutation: its description names it. */
    private boolean supportsIdempotencyDirective(Member field) {
        String directive = options.idempotencyDirective();
        return directive != null && schema.directives.containsKey(directive)
                && schema.directives.get(directive).locations().contains("FIELD")
                && field.description() != null && field.description().contains("@" + directive);
    }

    /**
     * The names of the mutations that take an idempotency key, for the module's judgement of a raw document:
     * those that document the directive, and those with a scalar argument of the key's name.
     */
    private void idempotencyFields(Out out, Type root) {
        String keyName = options.idempotencyKeyArgument();
        List<String> byDirective = root.fields().stream().filter(this::supportsIdempotencyDirective).map(Member::name).toList();
        List<String> byArgument = root.fields().stream()
                .filter(field -> keyName != null && field.arg(keyName) != null && !field.arg(keyName).type().list()
                        && schema.type(field.arg(keyName).type()).kind().equals("SCALAR"))
                .map(Member::name).toList();
        String directive = options.idempotencyDirective() != null && schema.directives.containsKey(options.idempotencyDirective())
                ? options.idempotencyDirective() : null;
        out.line("");
        out.line("    /** The field directive that carries an idempotency key in its argument {@code key}; null when the schema has none. */");
        out.line("    public static final String IDEMPOTENCY_DIRECTIVE = " + (directive == null ? "null" : "\"" + directive + "\"") + ";");
        out.line("");
        out.line("    /** The name of the argument that carries an idempotency key; null when the client has none. */");
        out.line("    public static final String IDEMPOTENCY_KEY_ARGUMENT = " + (keyName == null ? "null" : "\"" + keyName + "\"") + ";");
        out.line("");
        out.line("    /** The mutations whose description in the schema documents the idempotency directive. */");
        out.line("    public static final java.util.Set<String> IDEMPOTENCY_DIRECTIVE_FIELDS = " + setOf(byDirective) + ";");
        out.line("");
        out.line("    /** The mutations of the schema that have the idempotency key as an argument of their own. */");
        out.line("    public static final java.util.Set<String> IDEMPOTENCY_KEY_ARGUMENT_FIELDS = " + setOf(byArgument) + ";");
    }

    private static String setOf(List<String> names) {
        return "java.util.Set.of(" + names.stream().map(name -> "\"" + name + "\"").collect(Collectors.joining(", ")) + ")";
    }

    /** The expression that reads the idempotency key from an argument, or null when the argument holds none. */
    private String key(Member argument) {
        String keyName = options.idempotencyKeyArgument();
        if (keyName == null || argument.type().list()) {
            return null;
        }
        String parameter = name(argument.name(), Set.of());
        Type type = schema.type(argument.type());
        if (argument.name().equals(keyName) && type.kind().equals("SCALAR")) {
            return parameter;
        }
        boolean inInput = type.kind().equals("INPUT_OBJECT") && type.inputFields().stream()
                .anyMatch(field -> field.name().equals(keyName) && schema.type(field.type()).kind().equals("SCALAR") && !field.type().list());
        return inInput ? parameter + " == null ? null : " + parameter + "." + name(keyName, DATA_RESERVED) + "()" : null;
    }

    private void userErrors(Out out, Type payload) {
        List<String> errorTypes = schema.types.get(options.userErrorInterface()) == null ? List.of()
                : schema.types.get(options.userErrorInterface()).possibleTypes();
        StringBuilder selection = new StringBuilder();
        List<String> names = new ArrayList<>();
        for (Member field : payload.fields()) {
            Type type = schema.type(field.type());
            if (errorTypes.contains(type.name()) && field.args().isEmpty()) {
                String scalars = type.fields().stream()
                        .filter(member -> Set.of("SCALAR", "ENUM").contains(schema.type(member.type()).kind()))
                        .filter(member -> !member.deprecated() && member.args().isEmpty())
                        .map(Member::name).collect(Collectors.joining(" "));
                selection.append(selection.length() == 0 ? "" : " ").append(field.name()).append(" { ").append(scalars).append(" }");
                names.add(field.name());
            }
        }
        if (!names.isEmpty()) {
            out.line("            $userErrors(\"" + selection + "\", " + names.stream().map(name -> "\"" + name + "\"").collect(Collectors.joining(", ")) + ");");
        }
    }

    // ---- helpers -----------------------------------------------------------------------------------------------

    private String javaType(TypeRef ref) {
        if (ref.nonNull()) {
            return javaType(ref.ofType());
        }
        if (ref.kind().equals("LIST")) {
            return "List<" + javaType(ref.ofType()) + ">";
        }
        Type type = schema.types.get(ref.name());
        if (type == null) {
            throw new IllegalArgumentException("The schema refers to the type " + ref.name() + " and does not define it");
        }
        if (type.kind().equals("SCALAR")) {
            return BUILT_IN_SCALARS.getOrDefault(ref.name(), options.scalars().getOrDefault(ref.name(), "String"));
        }
        return connections.containsKey(ref.name()) ? "Connection<" + connections.get(ref.name()) + ">" : ref.name();
    }

    /** The Java name of a member: the GraphQL name, with an underscore added when Java or the class has taken it. */
    private static String name(String graphQlName, Set<String> reserved) {
        return KEYWORDS.contains(graphQlName) || OBJECT_METHODS.contains(graphQlName) || reserved.contains(graphQlName)
                ? graphQlName + "_" : graphQlName;
    }

    private static String free(String name, Set<String> taken) {
        return taken.contains(name) ? free(name + "_", taken) : name;
    }

    private static String capitalise(String name) {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static void deprecation(Out out, String indent, Member member) {
        if (member.deprecated()) {
            out.line(indent + "/** @deprecated " + doc(member.deprecationReason()) + " */");
            out.line(indent + "@Deprecated");
        }
    }

    /** Text that is safe inside a Java comment. */
    private static String doc(String text) {
        return text == null ? "" : text.replace("\\", "&#92;").replace("*/", "*&#47;").replaceAll("\\s+", " ").trim();
    }

    private Out start() {
        Out out = new Out();
        out.line("// Generated by the plugin commerce.graphql-client from the stored schema. Do not edit.");
        out.line("package " + options.packageName() + ";");
        out.line("");
        for (String name : new LinkedHashSet<>(List.of("JsonCreator", "JsonEnumDefaultValue", "JsonFormat", "JsonIgnoreProperties",
                "JsonInclude", "JsonProperty", "JsonSubTypes", "JsonTypeInfo"))) {
            out.line("import com.fasterxml.jackson.annotation." + name + ";");
        }
        out.line("import com.fasterxml.jackson.databind.JsonNode;");
        out.line("import " + RUNTIME_PACKAGE + ".Connection;");
        out.line("");
        out.line("import java.util.List;");
        out.line("import java.util.function.Consumer;");
        out.line("");
        return out;
    }

    private void write(String className, Out out) throws IOException {
        Files.writeString(directory.resolve(className + ".java"), out.text);
        files++;
    }

    private static final class Out {

        private final StringBuilder text = new StringBuilder();

        void line(String line) {
            text.append(line).append('\n');
        }
    }
}
