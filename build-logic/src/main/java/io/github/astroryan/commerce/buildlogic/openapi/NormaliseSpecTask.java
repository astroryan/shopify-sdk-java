package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

/** Writes the normalised specification and the generator's configuration file for one client. */
@CacheableTask
public abstract class NormaliseSpecTask extends DefaultTask {

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getSpec();

    @InputFile
    @Optional
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getOverrides();

    @Nested
    @Optional
    public abstract Property<NormaliserRules> getRules();

    @Input
    public abstract Property<String> getPackageName();

    @Input
    public abstract Property<String> getClientName();

    @OutputFile
    public abstract RegularFileProperty getNormalisedSpec();

    @OutputFile
    public abstract RegularFileProperty getGeneratorConfig();

    @TaskAction
    void normalise() {
        try {
            JsonNode raw = SpecNormaliser.read(Files.readAllBytes(getSpec().get().getAsFile().toPath()));
            JsonNode overrides = getOverrides().isPresent()
                    ? SpecNormaliser.read(Files.readAllBytes(getOverrides().get().getAsFile().toPath()))
                    : null;
            ObjectNode spec;
            try {
                spec = SpecNormaliser.normalise(raw, getRules().getOrNull(), overrides);
            } catch (SpecException e) {
                throw new GradleException(getSpec().get().getAsFile() + ": " + e.getMessage(), e);
            }
            Files.write(getNormalisedSpec().get().getAsFile().toPath(), SpecNormaliser.write(spec));
            Files.write(getGeneratorConfig().get().getAsFile().toPath(), SpecNormaliser.write(generatorConfig()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The client class is the one supporting file; the generator learns of it only through a config file. */
    private ObjectNode generatorConfig() {
        ObjectNode config = JsonNodeFactory.instance.objectNode();
        config.putObject("files").putObject("client.mustache")
                .put("templateType", "SupportingFiles")
                .put("folder", "src/main/java/" + getPackageName().get().replace('.', '/'))
                .put("destinationFilename", getClientName().get() + ".java");
        return config;
    }
}
