package io.github.astroryan.commerce.starter.readme;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps README.md, MIGRATION.md and the starter's README.md in step with the code. A Java code block of
 * these documents must be, character for character after its indentation is removed, the text between a
 * {@code tag::name[]} and an {@code end::name[]} comment of a class in this package, which the build
 * compiles against all four platform modules. The capability table, the configuration keys and the
 * coordinates of the documents are compared with the adapters' capability tables, the starter's
 * configuration metadata and the build.
 *
 * <p>To change a sample: change it in its class here, then copy it into the document.
 */
class DocumentationSamplesTest {

    // Gradle runs the tests of a module in the module's directory
    private static final Path ROOT = Path.of("..");
    private static final Path SAMPLES = Path.of("src/test/java/io/github/astroryan/commerce/starter/readme");
    private static final List<String> DOCUMENTS = List.of("README.md", "MIGRATION.md", "spring-boot-starter/README.md");
    private static final Set<String> MODULES =
        Set.of("core", "shopify", "shopline-global", "shopline-asia", "cafe24", "spring-boot-starter");

    private static final Pattern TAGGED = Pattern.compile("// tag::([a-z0-9-]+)\\[]\\R(.*?)\\R[ \\t]*// end::\\1\\[]", Pattern.DOTALL);
    private static final Pattern FENCED = Pattern.compile("^```([a-z]*)\\R(.*?)\\R```$", Pattern.DOTALL | Pattern.MULTILINE);

    @Test
    void everyJavaBlockOfTheDocumentsIsACompiledSample() {
        Map<String, String> samples = samples();
        Set<String> used = new TreeSet<>();
        for (String document : DOCUMENTS) {
            List<String> blocks = blocks(document, "java");
            if (document.equals("README.md")) {
                assertThat(blocks).as("Java blocks of README.md").isNotEmpty();
            }
            for (String block : blocks) {
                List<String> names = samples.entrySet().stream()
                    .filter(sample -> sample.getValue().equals(block)).map(Map.Entry::getKey).toList();
                assertThat(names).as("This Java block of %s is not the text of a sample in %s:%n%s", document, SAMPLES, block).isNotEmpty();
                used.addAll(names);
            }
        }
        // a sample nobody shows is a sample nobody keeps true
        assertThat(used).as("samples shown in a document").containsExactlyElementsOf(new TreeSet<>(samples.keySet()));
    }

    @Test
    void theCapabilityTableOfTheReadmeIsTheOneOfTheCode() throws IOException {
        CommerceRuntime runtime = CommerceRuntime.builder().build();
        try {
            Map<String, Capabilities> platforms = new LinkedHashMap<>();
            platforms.put("Shopify", Shopify.create(ShopifyApp.builder().clientId("id").clientSecret("secret").build(), runtime)
                .adapter().client(StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com")).capabilities());
            platforms.put("SHOPLINE global", ShoplineGlobal.create(ShoplineGlobalApp.builder().appKey("key").appSecret("secret").build(), runtime)
                .adapter().client(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme")).capabilities());
            platforms.put("SHOPLINE Asia", ShoplineAsia.create(ShoplineAsiaApp.builder("handle").build(), runtime)
                .adapter().client(StoreRef.of(Platform.SHOPLINE_ASIA, "5d3594c276e7ec003b7021bf")).capabilities());
            platforms.put("Cafe24", Cafe24.create(Cafe24App.builder().clientId("id").clientSecret("secret").build(), runtime)
                .adapter().client(StoreRef.of(Platform.CAFE24, "acmemall")).capabilities());

            StringBuilder table = new StringBuilder("| Capability | " + String.join(" | ", platforms.keySet()) + " |\n");
            table.append("| - |").append(" - |".repeat(platforms.size())).append('\n');
            for (Capability capability : Capability.values()) {
                table.append("| `").append(capability).append("` | ").append(platforms.values().stream()
                    .map(capabilities -> cell(capabilities.describe(capability))).collect(Collectors.joining(" | "))).append(" |\n");
            }
            // for the one who changes a capability table: the text to paste
            Path written = Path.of("build/readme/capability-table.md");
            Files.createDirectories(written.getParent());
            Files.writeString(written, table);

            assertThat(read("README.md")).as("The capability table of README.md is not the one of the code; the code's is in %s",
                written.toAbsolutePath()).contains(table);
        } finally {
            runtime.close();
        }
    }

    private static String cell(CapabilitySupport support) {
        if (!support.supported()) {
            return "no";
        }
        if (support.requiredExtension().isPresent()) {
            return "needs `" + support.requiredExtension().get().getSimpleName() + "`";
        }
        return support.note() == null ? "yes" : "limited";
    }

    @Test
    void everyConfigurationKeyOfTheDocumentsIsAKeyOfTheStarter() throws IOException {
        Set<String> known = new TreeSet<>();
        try (InputStream metadata = getClass().getResourceAsStream("/META-INF/spring-configuration-metadata.json")) {
            assertThat(metadata).as("the configuration metadata the annotation processor writes").isNotNull();
            for (JsonNode property : new ObjectMapper().readTree(metadata).path("properties")) {
                known.add(property.path("name").asText());
            }
        }
        // every platform prefix has the switch of CommercePlatformCondition, which is no field of a properties class
        for (Platform platform : Platform.values()) {
            known.add("commerce." + platform.key() + ".enabled");
        }
        assertThat(known).contains("commerce.shopify.client-id", "commerce.webhook.enabled");

        for (String document : DOCUMENTS) {
            String text = read(document);
            Set<String> named = new TreeSet<>();
            // a key in backticks, with or without "=value"; not Java such as `commerce.client(..)`
            Matcher inline = Pattern.compile("`(commerce\\.[a-z0-9.-]*[a-z0-9])(?![A-Za-z0-9(])[^`]*`").matcher(text);
            while (inline.find()) {
                named.add(inline.group(1));
            }
            for (String yaml : blocks(document, "yaml")) {
                named.addAll(yamlKeys(yaml));
            }
            for (String key : named) {
                assertThat(known.stream().anyMatch(name -> name.equals(key) || name.startsWith(key + ".")))
                    .as("%s names the configuration key %s, which the starter does not have", document, key).isTrue();
            }
        }
    }

    @Test
    void theCoordinatesOfTheDocumentsAreTheOnesTheBuildPublishes() {
        String version = System.getProperty("commerce.version").replace("-SNAPSHOT", "");
        Pattern coordinates = Pattern.compile("io\\.github\\.astroryan:([a-z0-9-]+)(?::([0-9][A-Za-z0-9.-]*))?");
        for (String document : DOCUMENTS) {
            Matcher found = coordinates.matcher(read(document));
            int count = 0;
            while (found.find()) {
                // MIGRATION.md also names the artifact of 1.x
                if (document.equals("MIGRATION.md") && !found.group(1).startsWith("commerce-sdk")) {
                    continue;
                }
                count++;
                assertThat(found.group(1)).as("an artifact named in %s", document).startsWith("commerce-sdk-");
                assertThat(MODULES).as("the module of %s in %s", found.group(), document).contains(found.group(1).substring("commerce-sdk-".length()));
                if (found.group(2) != null) {
                    assertThat(found.group(2)).as("the version of %s in %s", found.group(), document).isEqualTo(version);
                }
            }
            assertThat(count).as("coordinates in %s", document).isPositive();
        }
    }

    /** The samples by tag, without their common indentation. */
    private static Map<String, String> samples() {
        Map<String, String> samples = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(SAMPLES)) {
            for (Path file : files.filter(path -> path.toString().endsWith("Samples.java")).sorted().toList()) {
                Matcher tagged = TAGGED.matcher(Files.readString(file));
                while (tagged.find()) {
                    assertThat(samples.put(tagged.group(1), unindent(tagged.group(2)))).as("the tag %s is used twice", tagged.group(1)).isNull();
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertThat(samples).isNotEmpty();
        return samples;
    }

    private static List<String> blocks(String document, String language) {
        List<String> blocks = new ArrayList<>();
        Matcher fenced = FENCED.matcher(read(document));
        while (fenced.find()) {
            if (fenced.group(1).equals(language)) {
                blocks.add(unindent(fenced.group(2)));
            }
        }
        return blocks;
    }

    private static String read(String document) {
        try {
            return Files.readString(ROOT.resolve(document), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String unindent(String text) {
        List<String> lines = text.replace("\r\n", "\n").lines().map(String::stripTrailing).toList();
        int indent = lines.stream().filter(line -> !line.isEmpty())
            .mapToInt(line -> line.length() - line.stripLeading().length()).min().orElse(0);
        return lines.stream().map(line -> line.isEmpty() ? line : line.substring(indent)).collect(Collectors.joining("\n")).strip();
    }

    /** The dotted keys of the entries of a YAML block that have a value; enough for nested maps of scalars. */
    private static Set<String> yamlKeys(String yaml) {
        Set<String> keys = new TreeSet<>();
        List<String> path = new ArrayList<>();
        List<Integer> indents = new ArrayList<>();
        for (String raw : yaml.lines().toList()) {
            String line = raw.contains(" #") ? raw.substring(0, raw.indexOf(" #")) : raw;
            String content = line.strip();
            if (content.isEmpty() || content.startsWith("#") || content.startsWith("-") || !content.contains(":")) {
                continue;
            }
            int indent = line.length() - line.stripLeading().length();
            while (!indents.isEmpty() && indents.get(indents.size() - 1) >= indent) {
                indents.remove(indents.size() - 1);
                path.remove(path.size() - 1);
            }
            String key = content.substring(0, content.indexOf(':')).strip();
            String value = content.substring(content.indexOf(':') + 1).strip();
            path.add(key);
            indents.add(indent);
            if (!value.isEmpty() && path.get(0).equals("commerce")) {
                keys.add(String.join(".", path));
            }
        }
        return keys;
    }
}
