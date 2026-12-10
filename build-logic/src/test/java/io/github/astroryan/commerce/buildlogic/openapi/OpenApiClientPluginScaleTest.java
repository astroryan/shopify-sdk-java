package io.github.astroryan.commerce.buildlogic.openapi;

import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Point 2 of design section 4.2: an input shaped like SHOPLINE global's file generates in acceptable time
 * and with the same names on a second run. The measurements go to
 * {@code build/openapi-functional/scale-<operations>.txt}; no time is asserted.
 */
class OpenApiClientPluginScaleTest {

    private static final String BUILD_FILE = """
            plugins {
                id 'java-library'
                id 'commerce.openapi-client'
            }
            repositories {
                mavenCentral()
            }
            dependencies {
                api 'io.projectreactor:reactor-core:3.7.19'
                api 'com.fasterxml.jackson.core:jackson-databind:2.21.4'
            }
            tasks.withType(JavaCompile).configureEach {
                options.release = 17
            }
            openApiClients {
                admin {
                    spec = file('spec/raw.json')
                    packageName = 'io.github.astroryan.commerce.scale.admin.v20260901'
                    clientName = 'ScaleAdminApi'
                }
            }
            """;

    @Test
    void anInputOfTheSizeAndShapeOfShoplineGlobalGeneratesCompilesAndKeepsItsNames() throws IOException {
        measure(446);
    }

    @Test
    void anInputOfTheSizeOfTheLargestSpecificationGeneratesAndCompiles() throws IOException {
        measure(550);
    }

    private static void measure(int operations) throws IOException {
        FixtureProject project = FixtureProject.create("scale-" + operations);
        project.delete("src/test");
        project.write("build.gradle", BUILD_FILE.getBytes(StandardCharsets.UTF_8));
        byte[] raw = SpecNormaliser.write(ScaleSpec.withOperations(operations));
        project.write("spec/raw.json", raw);
        project.delete("spec/overrides.json");

        project.run("help");
        long start = System.nanoTime();
        project.run("normaliseOpenApiAdmin");
        long normalised = System.nanoTime();
        assertEquals(TaskOutcome.SUCCESS, project.run("generateOpenApiAdmin").task(":generateOpenApiAdmin").getOutcome());
        long generated = System.nanoTime();
        assertEquals(TaskOutcome.SUCCESS, project.run("compileJava").task(":compileJava").getOutcome());
        long compiled = System.nanoTime();
        Map<String, byte[]> first = project.snapshot("build/generated/openapi/admin");

        project.run("generateOpenApiAdmin", "--rerun-tasks");
        Map<String, byte[]> second = project.snapshot("build/generated/openapi/admin");

        assertEquals(first.keySet(), second.keySet(), "the same file names on a second run");
        first.forEach((file, content) -> assertArrayEquals(content, second.get(file), file));
        long methods = first.entrySet().stream().filter(e -> e.getKey().contains("/api/"))
                .mapToLong(e -> countOf(new String(e.getValue(), StandardCharsets.UTF_8), "WithResponse(")).sum();
        // each operation has the method, its WithResponse variant and the call from the one to the other
        assertEquals(operations * 2L, methods);

        long sourceFiles = first.keySet().stream().filter(file -> file.endsWith(".java")).count();
        long sourceBytes = first.entrySet().stream().filter(e -> e.getKey().endsWith(".java")).mapToLong(e -> e.getValue().length).sum();
        Map<String, byte[]> classes = project.snapshot("build/classes/java/main");
        long classBytes = classes.values().stream().mapToLong(bytes -> bytes.length).sum();
        String report = """
                operations                     %d
                raw specification              %d bytes
                normalised specification       %d bytes
                normalise (Gradle invocation)  %d ms
                generate (Gradle invocation)   %d ms
                compileJava (Gradle invocation, includes the 4 stand-in classes) %d ms
                generated .java files          %d (API classes %d, models %d)
                generated .java bytes          %d
                class files                    %d, %d bytes
                """.formatted(operations, raw.length,
                project.snapshot("build/openapi/admin").get("normalised.json").length,
                (normalised - start) / 1_000_000, (generated - normalised) / 1_000_000, (compiled - generated) / 1_000_000,
                sourceFiles, first.keySet().stream().filter(file -> file.contains("/api/")).count(),
                first.keySet().stream().filter(file -> file.contains("/model/")).count(),
                sourceBytes, classes.size(), classBytes);
        Files.writeString(Path.of("build", "openapi-functional", "scale-" + operations + ".txt"), report);
    }

    private static long countOf(String text, String part) {
        long count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
            count++;
        }
        return count;
    }
}
