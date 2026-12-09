package io.github.astroryan.commerce.buildlogic.graphql;

import com.fasterxml.jackson.databind.ObjectMapper;
import graphql.ExecutionResult;
import graphql.GraphQL;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.UnExecutableSchemaGenerator;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the plugin on a synthetic schema in a real Gradle build of the project in
 * {@code src/test/resources/graphql/fixture}, with the Gradle version of this build. The schema is
 * written in SDL; the test turns it into an introspection result, the format of a stored schema,
 * with the introspection query that the platform modules' fetch scripts send. The fixture's own
 * tests build documents and read responses with the generated client.
 */
class GraphQlClientPluginFunctionalTest {

    private static final String TYPE_REF = "kind name " + "ofType { kind name ".repeat(7) + "}".repeat(7);
    private static final String INTROSPECTION = """
            query IntrospectionQuery {
              __schema {
                queryType { name } mutationType { name } subscriptionType { name }
                types {
                  kind name description specifiedByURL isOneOf
                  fields(includeDeprecated: true) {
                    name description isDeprecated deprecationReason
                    args(includeDeprecated: true) { ...InputValue }
                    type { ...TypeRef }
                  }
                  inputFields(includeDeprecated: true) { ...InputValue }
                  interfaces { ...TypeRef }
                  enumValues(includeDeprecated: true) { name description isDeprecated deprecationReason }
                  possibleTypes { ...TypeRef }
                }
                directives { name description isRepeatable locations args(includeDeprecated: true) { ...InputValue } }
              }
            }
            fragment InputValue on __InputValue { name description defaultValue isDeprecated deprecationReason type { ...TypeRef } }
            fragment TypeRef on __Type { %s }
            """.formatted(TYPE_REF);

    private static final String RUNTIME_PACKAGE = "io.github.astroryan.commerce.graphql";

    private static Path project;
    private static BuildResult firstBuild;
    private static Map<String, byte[]> firstOutput;

    @BeforeAll
    static void buildFixture() throws Exception {
        Path source = Path.of(GraphQlClientPluginFunctionalTest.class.getResource("/graphql/fixture/settings.gradle").toURI()).getParent();
        project = Path.of("build", "graphql-functional", "fixture").toAbsolutePath();
        deleteTree(project);
        try (Stream<Path> files = Files.walk(source)) {
            for (Path file : files.toList()) {
                Path copy = project.resolve(source.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(copy);
                } else {
                    Files.copy(file, copy);
                }
            }
        }
        // The classes generated clients are built on: the core's sources themselves, compiled here with
        // Jackson alone. A dependency of theirs on the rest of the core fails this build.
        Path runtime = Path.of(System.getProperty("commerce.graphql.runtime.sources"));
        Path runtimeCopy = project.resolve("src/main/java").resolve(RUNTIME_PACKAGE.replace('.', '/'));
        Files.createDirectories(runtimeCopy);
        try (Stream<Path> files = Files.list(runtime)) {
            for (Path file : files.filter(file -> !file.getFileName().toString().equals("package-info.java")).toList()) {
                Files.copy(file, runtimeCopy.resolve(file.getFileName()));
            }
        }
        ExecutionResult introspection = GraphQL.newGraphQL(UnExecutableSchemaGenerator.makeUnExecutableSchema(
                new SchemaParser().parse(Files.readString(project.resolve("spec/schema.graphqls"))))).build().execute(INTROSPECTION);
        assertEquals(List.of(), introspection.getErrors());
        new ObjectMapper().writeValue(project.resolve("spec/schema.json").toFile(), introspection.toSpecification());

        firstBuild = run("build");
        firstOutput = snapshot("build/generated");
    }

    @Test
    void theSyntheticSchemaGeneratesAndCompilesForJava17() {
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":generateGraphQlFixture").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":compileJava").getOutcome());
        assertTrue(firstBuild.getOutput().contains("fixture.v1: 25 types, 9 queries, 5 mutations in 27 files"), firstBuild.getOutput());

        byte[] classFile = snapshot("build/classes/java/main").get("fixture/v1/Product.class");
        // class file major version 61 is Java 17
        assertEquals(61, ((classFile[6] & 0xff) << 8) | (classFile[7] & 0xff));
    }

    @Test
    void theGeneratedClientPassesItsTests() {
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":test").getOutcome());

        int tests = 0;
        for (byte[] report : snapshot("build/test-results/test").values()) {
            Matcher suite = Pattern.compile("<testsuite [^>]*tests=\"(\\d+)\" skipped=\"(\\d+)\" failures=\"(\\d+)\" errors=\"(\\d+)\"")
                    .matcher(new String(report, StandardCharsets.UTF_8));
            if (suite.find()) {
                tests += Integer.parseInt(suite.group(1));
                assertEquals("0/0/0", suite.group(2) + "/" + suite.group(3) + "/" + suite.group(4), "skipped/failures/errors");
            }
        }
        assertEquals(16, tests, "tests of the fixture that ran");
    }

    @Test
    void aSecondRunGivesByteIdenticalOutput() {
        BuildResult second = run("generateGraphQlFixture", "--rerun-tasks");
        Map<String, byte[]> secondOutput = snapshot("build/generated");

        assertEquals(TaskOutcome.SUCCESS, second.task(":generateGraphQlFixture").getOutcome());
        assertEquals(firstOutput.keySet(), secondOutput.keySet());
        firstOutput.forEach((file, content) -> assertArrayEquals(content, secondOutput.get(file), file));
        assertEquals(TaskOutcome.UP_TO_DATE, run("generateGraphQlFixture").task(":generateGraphQlFixture").getOutcome());
    }

    @Test
    void plainConnectionsAndRootTypesGetNoClass() {
        List<String> classes = firstOutput.keySet().stream().filter(file -> file.startsWith("graphql/fixture/fixture/v1/"))
                .map(file -> file.substring(file.lastIndexOf('/') + 1).replace(".java", "")).toList();

        assertEquals(List.of("ChargeInput", "ChargePayload", "DisplayableError", "ErrorCode", "FixtureMutations", "FixtureQueries",
                "Job", "Metafield", "Named", "Node", "Option", "OptionInput", "Owner", "PageInfo", "Product", "ProductCreatePayload",
                "ProductIdentifier", "ProductInput", "ProductStatus", "SearchConnection", "Shop", "StringConnection", "StringEdge",
                "UserError", "Variant", "VariantEdge", "VariantSortKeys"), classes);
        String payload = new String(firstOutput.get("graphql/fixture/fixture/v1/ProductCreatePayload.java"), StandardCharsets.UTF_8);
        assertFalse(payload.contains("query"), "a field that returns the query root is left out");
    }

    @Test
    void theGeneratedClientIsBuiltOnTheCoresClassesAndThePluginWritesNoCopyOfThem() {
        // Two modules that apply the plugin (shopify, shopline-global) share one Operation and one Connection type
        assertTrue(firstOutput.keySet().stream().allMatch(file -> file.startsWith("graphql/fixture/fixture/v1/")),
                firstOutput.keySet().toString());
        String queries = new String(firstOutput.get("graphql/fixture/fixture/v1/FixtureQueries.java"), StandardCharsets.UTF_8);
        String product = new String(firstOutput.get("graphql/fixture/fixture/v1/Product.java"), StandardCharsets.UTF_8);

        assertTrue(queries.contains(" extends " + RUNTIME_PACKAGE + ".Operation<"), queries);
        assertTrue(queries.contains("import " + RUNTIME_PACKAGE + ".Connection;"), queries);
        assertTrue(product.contains(" extends " + RUNTIME_PACKAGE + ".Selection<Selection>"), product);
    }

    @Test
    void aDeprecationReasonCannotEndTheComment() {
        String product = new String(firstOutput.get("graphql/fixture/fixture/v1/Product.java"), StandardCharsets.UTF_8);

        assertTrue(product.contains("/** @deprecated Use `name`. *&#47; is not the end. */"), product);
    }

    private static BuildResult run(String... arguments) {
        return GradleRunner.create()
                .withProjectDir(project.toFile())
                .withTestKitDir(new File("build/graphql-functional/testkit").getAbsoluteFile())
                .withPluginClasspath()
                .withArguments(arguments)
                .forwardOutput()
                .build();
    }

    /** Every file under a directory of the project: relative path to content. */
    private static Map<String, byte[]> snapshot(String directory) {
        Path root = project.resolve(directory);
        Map<String, byte[]> result = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                result.put(root.relativize(file).toString().replace(File.separatorChar, '/'), Files.readAllBytes(file));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return result;
    }

    private static void deleteTree(Path root) throws IOException {
        if (Files.exists(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
    }
}
