package io.github.astroryan.commerce.buildlogic.openapi;

import org.gradle.api.NamedDomainObjectContainer;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.Directory;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask;

import java.util.Map;

/**
 * The convention plugin {@code commerce.openapi-client}: for every entry of {@code openApiClients} it
 * registers {@code normaliseOpenApi<Name>} and {@code generateOpenApi<Name>} and adds the generated
 * sources to the main source set.
 */
public class OpenApiClientPlugin implements Plugin<Project> {

    /** Where the templates are on the plugin's classpath. */
    static final String TEMPLATES = "openapi/templates";

    @Override
    public void apply(Project project) {
        NamedDomainObjectContainer<OpenApiClientSpec> clients = project.getObjects().domainObjectContainer(OpenApiClientSpec.class);
        project.getExtensions().add("openApiClients", clients);
        clients.all(client -> register(project, client));
    }

    private void register(Project project, OpenApiClientSpec client) {
        String suffix = Character.toUpperCase(client.getName().charAt(0)) + client.getName().substring(1);
        Provider<Directory> work = project.getLayout().getBuildDirectory().dir("openapi/" + client.getName());
        Provider<Directory> output = project.getLayout().getBuildDirectory().dir("generated/openapi/" + client.getName());

        TaskProvider<NormaliseSpecTask> normalise = project.getTasks().register("normaliseOpenApi" + suffix, NormaliseSpecTask.class, task -> {
            task.setGroup("openapi");
            task.setDescription("Normalises the " + client.getName() + " OpenAPI specification.");
            task.getSpec().set(client.getSpec());
            task.getOverrides().set(client.getOverrides());
            task.getRules().set(client.getRules());
            task.getPackageName().set(client.getPackageName());
            task.getClientName().set(client.getClientName());
            task.getNormalisedSpec().set(work.map(dir -> dir.file("normalised.json")));
            task.getGeneratorConfig().set(work.map(dir -> dir.file("generator-config.json")));
        });

        TaskProvider<GenerateTask> generate = project.getTasks().register("generateOpenApi" + suffix, GenerateTask.class, task -> {
            task.setGroup("openapi");
            task.setDescription("Generates the " + client.getName() + " client from the normalised specification.");
            task.getGeneratorName().set("java");
            task.getLibrary().set("native");
            task.getInputSpec().set(normalise.flatMap(NormaliseSpecTask::getNormalisedSpec));
            task.getConfigFile().set(normalise.flatMap(NormaliseSpecTask::getGeneratorConfig));
            task.getOutputDir().set(output);
            task.getTemplateResourcePath().set(TEMPLATES);
            task.getInvokerPackage().set(client.getPackageName());
            task.getApiPackage().set(client.getPackageName().map(name -> name + ".api"));
            task.getModelPackage().set(client.getPackageName().map(name -> name + ".model"));
            task.getAdditionalProperties().put("clientName", client.getClientName());
            // API classes, models and the client class; none of the generator's own supporting files
            task.getGlobalProperties().set(client.getClientName().map(name ->
                    Map.of("apis", "", "models", "", "supportingFiles", name + ".java")));
            task.getConfigOptions().set(Map.of(
                    "hideGenerationTimestamp", "true",
                    "openApiNullable", "false",
                    "dateLibrary", "java8"));
            task.getGenerateApiTests().set(false);
            task.getGenerateModelTests().set(false);
            task.getGenerateApiDocumentation().set(false);
            task.getGenerateModelDocumentation().set(false);
            // the normaliser is the gate; the platforms' specifications do not pass the generator's validation
            task.getValidateSpec().set(false);
            task.getCleanupOutput().set(true);
        });

        project.getPluginManager().withPlugin("java", plugin ->
                project.getExtensions().getByType(SourceSetContainer.class).getByName("main").getJava()
                        .srcDir(generate.flatMap(task -> task.getOutputDir().dir("src/main/java"))));
    }
}
