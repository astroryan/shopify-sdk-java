package io.github.astroryan.commerce.buildlogic.openapi;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * A copy of the project in {@code src/test/resources/openapi/fixture}, built with the Gradle version of
 * this build and the plugin under test. The copy is under {@code build/openapi-functional}, so that the
 * generated files of the last run can be read afterwards.
 */
final class FixtureProject {

    final Path dir;

    private FixtureProject(Path dir) {
        this.dir = dir;
    }

    static FixtureProject create(String name) {
        try {
            Path source = Path.of(FixtureProject.class.getResource("/openapi/fixture/settings.gradle").toURI()).getParent();
            Path target = Path.of("build", "openapi-functional", name).toAbsolutePath();
            deleteTree(target);
            try (Stream<Path> files = Files.walk(source)) {
                for (Path file : files.toList()) {
                    Path copy = target.resolve(source.relativize(file).toString());
                    if (Files.isDirectory(file)) {
                        Files.createDirectories(copy);
                    } else {
                        Files.copy(file, copy);
                    }
                }
            }
            return new FixtureProject(target);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    void write(String file, byte[] content) {
        try {
            Files.write(dir.resolve(file), content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void delete(String directory) {
        try {
            deleteTree(dir.resolve(directory));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    BuildResult run(String... arguments) {
        return GradleRunner.create()
                .withProjectDir(dir.toFile())
                .withTestKitDir(new File("build/openapi-functional/testkit").getAbsoluteFile())
                .withPluginClasspath()
                .withArguments(arguments)
                .forwardOutput()
                .build();
    }

    /** Every file under a directory of the project: relative path to content. */
    Map<String, byte[]> snapshot(String directory) {
        Path root = dir.resolve(directory);
        Map<String, byte[]> result = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                result.put(root.relativize(file).toString().replace(File.separatorChar, '/'), Files.readAllBytes(file));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return result;
    }

    static void deleteTree(Path root) throws IOException {
        if (Files.exists(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
    }
}
