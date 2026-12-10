package io.github.astroryan.commerce.testing;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every server of a test comes from {@link LocalServers}, in every module of the repository: this test reads
 * the test sources of all of them (the build declares them as inputs of the core's {@code test} task) and
 * fails on a server started another way, which could get a port that another program sends requests to.
 */
class LocalServerStartsTest {

    private static final String HELPER = "src/testFixtures/java/io/github/astroryan/commerce/testing/LocalServers.java";
    private static final String COPY_OF_HELPER =
        "build-logic/src/test/resources/openapi/fixture/src/test/java/io/github/astroryan/commerce/testing/LocalServers.java";
    private static final Set<String> NOT_SOURCES = Set.of("build", ".gradle", ".git", "node_modules");
    // A server made without LocalServers, or a mock server given a socket factory of the test's own
    private static final Pattern OTHER_START = Pattern.compile("new\\s+MockWebServer\\s*\\(|new\\s+ServerSocket\\s*\\("
        + "|ServerSocketChannel\\s*\\.\\s*open\\s*\\(|Https?Server\\s*\\.\\s*create\\s*\\(|\\.\\s*bindNow\\s*\\("
        + "|new\\s+WireMockServer\\s*\\(|setServerSocketFactory\\s*\\(");

    private final Path root = repositoryRoot();

    @Test
    void noTestStartsAServerWithoutLocalServers() throws IOException {
        List<Path> sources = testSources();
        Path helper = root.resolve("core").resolve(HELPER);
        Path copy = root.resolve(COPY_OF_HELPER);
        // the search reaches the modules, the contract kit and the projects of build-logic
        assertThat(sources).contains(helper, copy,
            root.resolve("shopify/src/test/java/io/github/astroryan/commerce/shopify/MockShopify.java"),
            root.resolve("core/src/testFixtures/java/io/github/astroryan/commerce/contract/MockContractBackend.java"),
            root.resolve("build-logic/openapi-client-test/src/test/java/io/github/astroryan/commerce/synthetic/GeneratedClientOnCoreTest.java"));

        List<String> found = new ArrayList<>();
        for (Path source : sources) {
            if (source.equals(helper) || source.equals(copy)) {
                continue;
            }
            List<String> lines = Files.readAllLines(source);
            for (int number = 0; number < lines.size(); number++) {
                if (OTHER_START.matcher(lines.get(number)).find()) {
                    found.add(root.relativize(source) + ":" + (number + 1) + ": " + lines.get(number).strip());
                }
            }
        }

        assertThat(found).as("servers of tests that do not come from LocalServers.mockWebServer() or LocalServers.listen()")
            .isEmpty();
    }

    @Test
    void theCopyForTheProjectThatIsBuiltOnItsOwnIsTheSameFile() throws IOException {
        assertThat(Files.readString(root.resolve(COPY_OF_HELPER)))
            .isEqualTo(Files.readString(root.resolve("core").resolve(HELPER)));
    }

    /** The Java files under a {@code src/test} or {@code src/testFixtures} directory, anywhere in the repository. */
    private List<Path> testSources() throws IOException {
        List<Path> sources = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                return NOT_SOURCES.contains(dir.getFileName().toString()) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                String path = root.relativize(file).toString().replace('\\', '/');
                if (path.endsWith(".java") && (path.contains("src/test/") || path.contains("src/testFixtures/"))) {
                    sources.add(file);
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return sources;
    }

    private static Path repositoryRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (!(Files.exists(dir.resolve("settings.gradle")) && Files.isDirectory(dir.resolve("build-logic")))) {
            dir = dir.getParent();
            if (dir == null) {
                throw new IllegalStateException("The repository root was not found above " + Path.of("").toAbsolutePath());
            }
        }
        return dir;
    }
}
