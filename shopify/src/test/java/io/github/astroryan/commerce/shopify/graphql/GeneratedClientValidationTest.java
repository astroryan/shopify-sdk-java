package io.github.astroryan.commerce.shopify.graphql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.junit.jupiter.api.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every operation and every selection method of the generated Admin and Storefront clients, checked
 * with graphql-java's validator against the schema files they were generated from.
 * <ul>
 *   <li>Operations: each factory method of the {@code …Queries} and {@code …Mutations} classes is
 *       called, every optional argument is set, and the document with the default selection is
 *       validated. The number of methods must be the number of root fields of the schema.</li>
 *   <li>Selections: for each type of the schema every method of its selection class is called with
 *       all arguments, and the resulting selection set is validated as the body of a probe field
 *       that the test adds to the query type for that type.</li>
 * </ul>
 */
class GeneratedClientValidationTest {

    private static final String PROBE = "sdkProbe";

    @Test
    void everyAdminOperationValidatesAgainstTheStoredSchema() throws Exception {
        Client admin = new Client("spec/admin-2026-10.json", "io.github.astroryan.commerce.shopify.admin.v2026_10", "Admin");

        assertThat(admin.validateOperations("Queries")).isEqualTo(298);
        assertThat(admin.validateOperations("Mutations")).isEqualTo(537);
    }

    @Test
    void everyAdminSelectionValidatesAgainstTheStoredSchema() throws Exception {
        Client admin = new Client("spec/admin-2026-10.json", "io.github.astroryan.commerce.shopify.admin.v2026_10", "Admin");

        // 2,117 objects, 61 interfaces and 59 unions, less the two root types and 203 connections with their edges
        assertThat(admin.validateSelections()).isEqualTo(2117 + 61 + 59 - 2 - 2 * 203);
    }

    @Test
    void everyStorefrontOperationValidatesAgainstTheStoredSchema() throws Exception {
        Client storefront = new Client("spec/storefront-2026-10.json", "io.github.astroryan.commerce.shopify.storefront.v2026_10", "Storefront");

        assertThat(storefront.validateOperations("Queries")).isEqualTo(34);
        assertThat(storefront.validateOperations("Mutations")).isEqualTo(41);
    }

    @Test
    void everyStorefrontSelectionValidatesAgainstTheStoredSchema() throws Exception {
        Client storefront = new Client("spec/storefront-2026-10.json", "io.github.astroryan.commerce.shopify.storefront.v2026_10", "Storefront");

        // 23 plain connections with their edges
        assertThat(storefront.validateSelections()).isEqualTo(266 + 11 + 16 - 2 - 2 * 23);
    }

    private static final class Client {

        private final JsonNode schemaJson;
        private final String packageName;
        private final String clientName;
        private final GraphQLSchema schema;
        private final List<String> compositeTypes = new ArrayList<>();

        @SuppressWarnings("unchecked")
        Client(String schemaFile, String packageName, String clientName) throws Exception {
            this.packageName = packageName;
            this.clientName = clientName;
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(new File(schemaFile));
            this.schemaJson = root.path("data").path("__schema");
            String queryType = schemaJson.path("queryType").path("name").asText();
            String mutationType = schemaJson.path("mutationType").path("name").asText();

            StringBuilder probes = new StringBuilder("extend type " + queryType + " {\n");
            for (JsonNode type : schemaJson.path("types")) {
                String name = type.path("name").asText();
                if (Set.of("OBJECT", "INTERFACE", "UNION").contains(type.path("kind").asText()) && !name.startsWith("__")
                    && !name.equals(queryType) && !name.equals(mutationType)) {
                    compositeTypes.add(name);
                    probes.append("  ").append(PROBE).append(name).append(": ").append(name).append('\n');
                }
            }
            TypeDefinitionRegistry registry = new SchemaParser().buildRegistry(
                new IntrospectionResultToSchema().createSchemaDefinition(mapper.convertValue(root.path("data"), Map.class)));
            registry.merge(new SchemaParser().parse(probes + "}"));
            this.schema = UnExecutableSchemaGenerator.makeUnExecutableSchema(registry);
        }

        /** Returns the number of operations validated. */
        int validateOperations(String kind) throws Exception {
            Class<?> factories = Class.forName(packageName + "." + clientName + kind);
            Set<String> failures = new TreeSet<>();
            int operations = 0;
            for (Method factory : factories.getDeclaredMethods()) {
                if (!Modifier.isStatic(factory.getModifiers()) || !Modifier.isPublic(factory.getModifiers())) {
                    continue;
                }
                Operation<?> operation = (Operation<?>) factory.invoke(null, dummies(factory));
                // every optional argument, and the idempotency directive where the mutation has it
                for (Method setter : operation.getClass().getDeclaredMethods()) {
                    if (Modifier.isPublic(setter.getModifiers()) && setter.getReturnType() == operation.getClass()
                        && !setter.getName().equals("select") && !setter.isSynthetic()) {
                        setter.invoke(operation, setter.getParameterTypes()[0] == String.class ? new Object[] {"x"} : dummies(setter));
                    }
                }
                validate(factory.getName(), operation.request().document(), failures);
                operations++;
            }
            assertThat(failures).isEmpty();
            return operations;
        }

        /** Returns the number of selection classes validated. */
        int validateSelections() throws Exception {
            Set<String> failures = new TreeSet<>();
            List<String> withoutClass = new ArrayList<>();
            int selections = 0;
            for (String typeName : compositeTypes) {
                Class<?> selectionClass;
                try {
                    selectionClass = Class.forName(packageName + "." + typeName + "$Selection");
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
            // only the plain connections and their edges have no class
            assertThat(withoutClass).allMatch(name -> name.endsWith("Connection") || name.endsWith("Edge"));
            return selections;
        }

        private void validate(String name, String document, Set<String> failures) {
            ParseAndValidateResult result = ParseAndValidate.parseAndValidate(schema, ExecutionInput.newExecutionInput(document).build());
            if (result.isFailure()) {
                failures.add(name + ": " + result.getErrors() + " in " + document);
            }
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

    private static Object[] dummies(Method method) throws Exception {
        Type[] types = method.getGenericParameterTypes();
        Object[] values = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = dummy(types[i]);
        }
        return values;
    }

    // An argument value is never validated here, only its declared type: null will do
    private static Object dummy(Type type) throws Exception {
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
