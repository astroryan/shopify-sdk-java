package io.github.astroryan.commerce.buildlogic.graphql;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

import javax.inject.Inject;

/** Generates the client of one stored schema. It reads the schema file and nothing else. */
@CacheableTask
public abstract class GenerateGraphQlClientTask extends DefaultTask {

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getSchema();

    @Input
    public abstract Property<String> getPackageName();

    @Input
    public abstract Property<String> getRuntimePackage();

    @Input
    public abstract Property<String> getClientName();

    @Input
    public abstract MapProperty<String, String> getScalars();

    @Input
    @Optional
    public abstract Property<String> getIdempotencyDirective();

    @Input
    @Optional
    public abstract Property<String> getIdempotencyKeyArgument();

    @Input
    @Optional
    public abstract Property<String> getUserErrorInterface();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    @Inject
    protected abstract FileSystemOperations getFiles();

    @TaskAction
    void generate() {
        // a type that left the schema must leave the output
        getFiles().delete(spec -> spec.delete(getOutputDirectory()));
        ClientGenerator.Result result = ClientGenerator.generate(
                Schema.read(getSchema().get().getAsFile()),
                new ClientGenerator.Options(getPackageName().get(), getRuntimePackage().get(), getClientName().get(),
                        getScalars().get(), getIdempotencyDirective().getOrNull(), getIdempotencyKeyArgument().getOrNull(),
                        getUserErrorInterface().getOrNull()),
                getOutputDirectory().get().getAsFile().toPath());
        getLogger().lifecycle("{}: {} types, {} queries, {} mutations in {} files", getPackageName().get(),
                result.types(), result.queries(), result.mutations(), result.files());
    }
}
