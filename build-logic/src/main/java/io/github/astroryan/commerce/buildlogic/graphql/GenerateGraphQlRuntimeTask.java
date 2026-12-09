package io.github.astroryan.commerce.buildlogic.graphql;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;

import javax.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Writes the classes that the generated clients of a module share, into the module's runtime package. */
@CacheableTask
public abstract class GenerateGraphQlRuntimeTask extends DefaultTask {

    /** Where the sources are on the plugin's classpath. */
    static final String SOURCES = "/graphql/runtime/";
    static final List<String> CLASSES = List.of("Selection", "Arguments", "Operation", "Connection");
    static final String PACKAGE_PLACEHOLDER = "__RUNTIME_PACKAGE__";

    @Input
    public abstract Property<String> getRuntimePackage();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    @Inject
    protected abstract FileSystemOperations getFiles();

    @TaskAction
    void generate() {
        getFiles().delete(spec -> spec.delete(getOutputDirectory()));
        String packageName = getRuntimePackage().get();
        Path directory = getOutputDirectory().get().getAsFile().toPath().resolve(packageName.replace('.', '/'));
        try {
            Files.createDirectories(directory);
            for (String name : CLASSES) {
                try (InputStream in = GenerateGraphQlRuntimeTask.class.getResourceAsStream(SOURCES + name + ".java")) {
                    String source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    Files.writeString(directory.resolve(name + ".java"), source.replace(PACKAGE_PLACEHOLDER, packageName));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
