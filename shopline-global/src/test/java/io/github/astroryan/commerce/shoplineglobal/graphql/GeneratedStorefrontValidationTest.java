package io.github.astroryan.commerce.shoplineglobal.graphql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import graphql.ExecutionInput;
import graphql.ParseAndValidate;
import graphql.ParseAndValidateResult;
import graphql.introspection.IntrospectionResultToSchema;
import graphql.schema.GraphQLSchema;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import graphql.schema.idl.UnExecutableSchemaGenerator;
import io.github.astroryan.commerce.graphql.Arguments;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.graphql.Selection;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every operation and every selection method of the generated Storefront client, checked with graphql-java's
 * validator against {@code spec/storefront-v20260901.json}, the file it was generated from. The method is the
 * one of the Shopify module's {@code GeneratedClientValidationTest}:
 * <ul>
 *   <li>Operations: each factory method of {@code StorefrontQueries} and {@code StorefrontMutations} is
 *       called, every optional argument is set, and the document with the default selection is validated.
 *       The number of methods must be the number of root fields of the schema.</li>
 *   <li>Selections: for each type of the schema every method of its selection class is called with all
 *       arguments, and the resulting selection set is validated as the body of a probe field that the test
 *       adds to the query type for that type.</li>
 * </ul>
 */
class GeneratedStorefrontValidationTest {

    private static final String PACKAGE = "io.github.astroryan.commerce.shoplineglobal.storefront.v20260901";
    private static final String PROBE = "sdkProbe";

    private static GraphQLSchema schema;
    private static final List<String> COMPOSITE_TYPES = new ArrayList<>();

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void readTheStoredSchema() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(new File("spec/storefront-v20260901.json"));
        JsonNode schemaJson = root.path("data").path("__schema");
        String queryType = schemaJson.path("queryType").path("name").asText();
        String mutationType = schemaJson.path("mutationType").path("name").asText();
        // The published file leaves "directives" out, which the converter of graphql-java reads without a check
        if (!schemaJson.has("directives")) {
            ((ObjectNode) schemaJson).putArray("directives");
        }
        // Nor do 23 type references of the file have a "kind" ({"name": "PageInfo"}); it is the kind of the
        // type they name. The generator reads such a reference by its name alone.
        Map<String, String> kinds = new HashMap<>();
        schemaJson.path("types").forEach(type -> kinds.put(type.path("name").asText(), type.path("kind").asText()));
        int repaired = 0;
        for (JsonNode type : schemaJson.path("types")) {
            if (!type.path("name").asText().startsWith("__")) {
                repaired += addMissingKinds(type, kinds);
            }
        }
        assertThat(repaired).as("type references without a kind in the stored file").isEqualTo(23);

        StringBuilder probes = new StringBuilder("extend type " + queryType + " {\n");
        for (JsonNode type : schemaJson.path("types")) {
            String name = type.path("name").asText();
            if (Set.of("OBJECT", "INTERFACE", "UNION").contains(type.path("kind").asText()) && !name.startsWith("__")
                && !name.equals(queryType) && !name.equals(mutationType)) {
                COMPOSITE_TYPES.add(name);
                probes.append("  ").append(PROBE).append(name).append(": ").append(name).append('\n');
            }
        }
        TypeDefinitionRegistry registry = new SchemaParser().buildRegistry(
            new IntrospectionResultToSchema().createSchemaDefinition(mapper.convertValue(root.path("data"), Map.class)));
        registry.merge(new SchemaParser().parse(probes + "}"));
        schema = UnExecutableSchemaGenerator.makeUnExecutableSchema(registry);
    }

    @Test
    void everyStorefrontOperationValidatesAgainstTheStoredSchema() throws Exception {
        assertThat(validateOperations("StorefrontQueries")).isEqualTo(61);
        assertThat(validateOperations("StorefrontMutations")).isEqualTo(52);
    }

    @Test
    void everyStorefrontSelectionValidatesAgainstTheStoredSchema() throws Exception {
        Set<String> failures = new TreeSet<>();
        List<String> withoutClass = new ArrayList<>();
        int selections = 0;
        for (String typeName : COMPOSITE_TYPES) {
            Class<?> selectionClass;
            try {
                selectionClass = Class.forName(PACKAGE + "." + typeName + "$Selection");
            } catch (ClassNotFoundException e) {
                withoutClass.add(typeName);
                continue;
            }
            Selection<?> selection = (Selection<?>) selectionClass.getConstructor().newInstance();
            selectEverything(selection);
            validate(typeName, new Probe(PROBE + typeName, selection).request().document(), failures);
            selections++;
        }

        assertThat(failures).isEmpty();
        // Only the plain connections (exactly edges, nodes and pageInfo) and their edges have no class
        assertThat(withoutClass).allMatch(name -> name.endsWith("Connection") || name.endsWith("Edge"));
        // 239 objects, 1 interface and 3 unions, less the two root types and 13 plain connections with their edges
        assertThat(selections).isEqualTo(239 + 1 + 3 - 2 - 2 * 13);
    }

    private static int addMissingKinds(JsonNode node, Map<String, String> kinds) {
        int repaired = 0;
        for (Map.Entry<String, JsonNode> field : node.properties()) {
            JsonNode value = field.getValue();
            if (Set.of("type", "ofType").contains(field.getKey()) && value.isObject() && !value.has("kind")) {
                ((ObjectNode) value).put("kind", kinds.get(value.path("name").asText()));
                repaired++;
            }
            if (value.isObject()) {
                repaired += addMissingKinds(value, kinds);
            } else if (value.isArray()) {
                for (JsonNode element : value) {
                    repaired += addMissingKinds(element, kinds);
                }
            }
        }
        return repaired;
    }

    /** Returns the number of operations validated. */
    private static int validateOperations(String className) throws Exception {
        Set<String> failures = new TreeSet<>();
        int operations = 0;
        for (Method factory : Class.forName(PACKAGE + "." + className).getDeclaredMethods()) {
            if (!Modifier.isStatic(factory.getModifiers()) || !Modifier.isPublic(factory.getModifiers())) {
                continue;
            }
            Operation<?> operation = (Operation<?>) factory.invoke(null, dummies(factory));
            for (Method setter : operation.getClass().getDeclaredMethods()) {
                if (Modifier.isPublic(setter.getModifiers()) && setter.getReturnType() == operation.getClass()
                    && !setter.getName().equals("select") && !setter.isSynthetic()) {
                    setter.invoke(operation, dummies(setter));
                }
            }
            validate(factory.getName(), operation.request().document(), failures);
            operations++;
        }
        assertThat(failures).isEmpty();
        return operations;
    }

    private static void validate(String name, String document, Set<String> failures) {
        ParseAndValidateResult result = ParseAndValidate.parseAndValidate(schema, ExecutionInput.newExecutionInput(document).build());
        if (result.isFailure()) {
            failures.add(name + ": " + result.getErrors() + " in " + document);
        }
    }

    /** A query for a probe field: only the selection matters. */
    private static final class Probe extends Operation<Object> {

        Probe(String field, Selection<?> selection) {
            super(false, field, Object.class, Shape.ONE, selection);
        }
    }

    // Calls every selecting method: the variant with the argument class last, so that it is the one sent
    private static void selectEverything(Selection<?> selection) throws Exception {
        Method[] methods = selection.getClass().getDeclaredMethods();
        Arrays.sort(methods, Comparator.comparing(Method::getName).thenComparing(Method::getParameterCount));
        for (Method method : methods) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.getName().equals("scalars")) {
                method.invoke(selection, dummies(method));
            }
        }
    }

    private static Object[] dummies(Method method) {
        Type[] types = method.getGenericParameterTypes();
        Object[] values = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = dummy(types[i]);
        }
        return values;
    }

    // An argument value is never validated here, only its declared type: null will do
    private static Object dummy(Type type) {
        if (type == int.class) {
            return 1;
        }
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() == Consumer.class) {
            Class<?> target = (Class<?>) parameterized.getActualTypeArguments()[0];
            if (Arguments.class.isAssignableFrom(target)) {
                return (Consumer<Object>) arguments -> {
                    for (Method setter : target.getDeclaredMethods()) {
                        if (Modifier.isPublic(setter.getModifiers()) && !setter.isSynthetic()) {
                            try {
                                setter.invoke(arguments, new Object[] {null});
                            } catch (ReflectiveOperationException e) {
                                throw new IllegalStateException(e);
                            }
                        }
                    }
                };
            }
            return (Consumer<Selection<?>>) Selection::typename;
        }
        return null;
    }
}
