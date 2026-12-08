package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the plugin on the synthetic specification in a real Gradle build of the fixture project, with the
 * Gradle version of this build. The fixture's own tests call the generated client against a mock server.
 */
class OpenApiClientPluginFunctionalTest {

    private static final String GENERATED = "build/generated/openapi/synthetic";
    private static final String SOURCES = "src/main/java/io/github/astroryan/commerce/synthetic/v1/";

    private static FixtureProject project;
    private static BuildResult firstBuild;
    private static Map<String, byte[]> firstOutput;
    private static byte[] firstNormalised;

    @BeforeAll
    static void buildFixture() {
        project = FixtureProject.create("fixture");
        firstBuild = project.run("build");
        firstOutput = project.snapshot(GENERATED);
        firstNormalised = project.snapshot("build/openapi/synthetic").get("normalised.json");
    }

    @Test
    void theSyntheticSpecificationGeneratesAndCompilesForJava17() {
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":normaliseOpenApiSynthetic").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":generateOpenApiSynthetic").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":compileJava").getOutcome());

        byte[] classFile = project.snapshot("build/classes/java/main")
                .get("io/github/astroryan/commerce/synthetic/v1/api/ProductsApi.class");
        // class file major version 61 is Java 17
        assertEquals(61, ((classFile[6] & 0xff) << 8) | (classFile[7] & 0xff));
    }

    @Test
    void theGeneratedClientPassesItsTestsAgainstAMockServer() {
        assertEquals(TaskOutcome.SUCCESS, firstBuild.task(":test").getOutcome());

        int tests = 0;
        for (byte[] report : project.snapshot("build/test-results/test").values()) {
            String xml = new String(report, StandardCharsets.UTF_8);
            Matcher suite = Pattern.compile("<testsuite [^>]*tests=\"(\\d+)\" skipped=\"(\\d+)\" failures=\"(\\d+)\" errors=\"(\\d+)\"").matcher(xml);
            if (suite.find()) {
                tests += Integer.parseInt(suite.group(1));
                assertEquals("0/0/0", suite.group(2) + "/" + suite.group(3) + "/" + suite.group(4), "skipped/failures/errors");
            }
        }
        assertEquals(11, tests, "tests of the fixture that ran");
    }

    @Test
    void aSecondRunGivesByteIdenticalOutput() throws IOException {
        long start = System.nanoTime();
        BuildResult second = project.run("generateOpenApiSynthetic", "--rerun-tasks");
        long millis = (System.nanoTime() - start) / 1_000_000;
        Map<String, byte[]> secondOutput = project.snapshot(GENERATED);
        // for the Task report: the size of the output and the time of one normalise-and-generate invocation
        Files.writeString(Path.of("build", "openapi-functional", "synthetic.txt"), "normalise and generate (Gradle invocation) %d ms%n.java files %d%n.java bytes %d%n"
                .formatted(millis, secondOutput.keySet().stream().filter(file -> file.endsWith(".java")).count(),
                        secondOutput.entrySet().stream().filter(e -> e.getKey().endsWith(".java")).mapToLong(e -> e.getValue().length).sum()));

        assertEquals(TaskOutcome.SUCCESS, second.task(":generateOpenApiSynthetic").getOutcome());
        assertArrayEquals(firstNormalised, project.snapshot("build/openapi/synthetic").get("normalised.json"));
        assertEquals(firstOutput.keySet(), secondOutput.keySet());
        firstOutput.forEach((file, content) -> assertArrayEquals(content, secondOutput.get(file), file));

        BuildResult third = project.run("generateOpenApiSynthetic");
        assertEquals(TaskOutcome.UP_TO_DATE, third.task(":generateOpenApiSynthetic").getOutcome());
    }

    @Test
    void aChangeOfThePlatformRulesNormalisesAgain() throws IOException {
        FixtureProject copy = FixtureProject.create("fixture-rules");
        copy.run("generateOpenApiSynthetic");
        assertEquals(TaskOutcome.UP_TO_DATE, copy.run("generateOpenApiSynthetic").task(":normaliseOpenApiSynthetic").getOutcome());

        String buildFile = Files.readString(copy.dir.resolve("build.gradle"));
        copy.write("build.gradle", buildFile.replace("(price|amount)", "(price|amount|cost)").getBytes(StandardCharsets.UTF_8));
        BuildResult changed = copy.run("generateOpenApiSynthetic");

        assertEquals(TaskOutcome.SUCCESS, changed.task(":normaliseOpenApiSynthetic").getOutcome());
        // the normalised file is the same as before, so nothing is generated again
        assertEquals(TaskOutcome.UP_TO_DATE, changed.task(":generateOpenApiSynthetic").getOutcome());
    }

    @Test
    void onlyApiClassesModelsAndTheClientAreGenerated() {
        List<String> unexpected = new ArrayList<>();
        for (String file : firstOutput.keySet()) {
            boolean ours = file.startsWith(SOURCES + "api/") || file.startsWith(SOURCES + "model/") || file.equals(SOURCES + "SyntheticApi.java");
            // the generator's own record of what it wrote
            boolean metadata = file.startsWith(".openapi-generator");
            if (!ours && !metadata) {
                unexpected.add(file);
            }
        }
        assertEquals(List.of(), unexpected);
        assertTrue(firstOutput.containsKey(SOURCES + "api/ProductsApi.java"));
    }

    @Test
    void anOperationDeprecatedInTheSpecificationIsDeprecatedInTheClient() {
        String productsApi = new String(firstOutput.get(SOURCES + "api/ProductsApi.java"), StandardCharsets.UTF_8);

        assertTrue(productsApi.contains("    @Deprecated\n    public Mono<Void> deleteAProduct(DeleteAProductRequest request) {"));
        assertFalse(productsApi.contains("    @Deprecated\n    public Mono<GetAProductResponse> getAProduct("));
    }

    @Test
    void theInlineProductOfThreeOperationsIsOneClass() {
        List<String> productModels = firstOutput.keySet().stream()
                .filter(file -> file.startsWith(SOURCES + "model/") && file.endsWith("Product.java")).toList();

        // CreateAProductResponseProduct and GetProductsResponseProductsItem were merged into the shortest name;
        // the request body's product has other fields and stays; the Front product is another schema
        assertEquals(List.of(SOURCES + "model/CreateAProductBodyProduct.java", SOURCES + "model/FrontProductGetResponseProduct.java",
                SOURCES + "model/GetAProductResponseProduct.java"), productModels);
    }

    @Test
    void theNormalisedSpecificationHasTheRepairs() {
        JsonNode spec = SpecNormaliser.read(firstNormalised);
        JsonNode schemas = spec.path("components").path("schemas");

        // common rules
        assertEquals("getOrdersById", spec.at("/paths/~1orders~1{id}/get/operationId").asText());
        assertEquals("postOrders", spec.at("/paths/~1orders/post/operationId").asText());
        assertEquals("SAFE", spec.at("/paths/~1orders/get/x-commerce-replay-safety").asText());
        assertEquals("UNSAFE", spec.at("/paths/~1orders/post/x-commerce-replay-safety").asText());
        assertFalse(firstNormalisedText().contains("\"name\" : \"Content-Type\""));
        assertFalse(firstNormalisedText().contains("\"name\" : \"Authorization\""));
        assertEquals("#/components/schemas/GetProductsResponse",
                spec.at("/paths/~1products~1products.json/get/responses/200/content/application~1json/schema/$ref").asText());
        assertFalse(schemas.path("Order").has("required"), "required is dropped on a schema only responses use");
        assertEquals("[\"email\"]", schemas.path("OrderCustomer").path("required").toString(), "and kept where a request uses it");
        // overrides.json
        assertEquals("listOrders", spec.at("/paths/~1orders/get/operationId").asText());
        assertEquals("postAdminOrders", spec.at("/paths/~1admin~1orders/post/operationId").asText());
        // the platform rules of the fixture's build.gradle
        assertEquals("array", schemas.at("/OrdersListResponse/properties/orders/type").asText());
        assertEquals("string", schemas.at("/OrdersListResponseOrdersItem/properties/payment_amount/type").asText());
        assertEquals("number", schemas.at("/OrdersListResponseOrdersItem/properties/payment_amount/format").asText());
        assertEquals("[{\"frontKey\":[]}]", spec.at("/paths/~1front~1products~1{product_no}/get/security").toString());
        assertEquals("[\"pending\",\"confirmed\",\"completed\",\"cancelled\"]", schemas.at("/OrderStatus/enum").toString());
        assertEquals("[\"order_items\"]", schemas.at("/PostOrdersBodyOrder/required").toString());
        assertFalse(schemas.path("PostOrdersBody").path("required").toString().contains("."));
        // extensions of the platform survive
        assertEquals("READ_ORDER", spec.at("/paths/~1admin~1orders/get/x-scope").asText());
    }

    private static String firstNormalisedText() {
        return new String(firstNormalised, StandardCharsets.UTF_8);
    }
}
