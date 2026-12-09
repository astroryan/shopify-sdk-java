package io.github.astroryan.commerce.buildlogic.graphql;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.SourceDirectorySet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;

/**
 * The convention plugin {@code commerce.graphql-client}: for every entry of {@code graphQlClients.clients}
 * it registers {@code generateGraphQl<Name>}, and once per module {@code generateGraphQlRuntime}. The
 * generated sources are added to the main source set. Nothing in it belongs to one platform: the schema
 * file, the packages and the platform's conventions are inputs.
 */
public class GraphQlClientPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        GraphQlClientsExtension extension = project.getExtensions().create("graphQlClients", GraphQlClientsExtension.class);

        TaskProvider<GenerateGraphQlRuntimeTask> runtime = project.getTasks().register("generateGraphQlRuntime", GenerateGraphQlRuntimeTask.class, task -> {
            task.setGroup("graphql");
            task.setDescription("Writes the classes shared by the generated GraphQL clients.");
            task.getRuntimePackage().set(extension.getRuntimePackage());
            task.getOutputDirectory().set(project.getLayout().getBuildDirectory().dir("generated/graphql-runtime"));
        });
        addToMain(project, runtime);

        extension.getClients().all(client -> {
            String suffix = Character.toUpperCase(client.getName().charAt(0)) + client.getName().substring(1);
            TaskProvider<GenerateGraphQlClientTask> generate = project.getTasks().register("generateGraphQl" + suffix, GenerateGraphQlClientTask.class, task -> {
                task.setGroup("graphql");
                task.setDescription("Generates the " + client.getName() + " client from its stored schema.");
                task.getSchema().set(client.getSchema());
                task.getPackageName().set(client.getPackageName());
                task.getRuntimePackage().set(extension.getRuntimePackage());
                task.getClientName().set(client.getClientName());
                task.getScalars().set(client.getScalars());
                task.getIdempotencyDirective().set(client.getIdempotencyDirective());
                task.getIdempotencyKeyArgument().set(client.getIdempotencyKeyArgument());
                task.getUserErrorInterface().set(client.getUserErrorInterface());
                task.getOutputDirectory().set(project.getLayout().getBuildDirectory().dir("generated/graphql/" + client.getName()));
            });
            addToMain(project, generate);
        });
    }

    private static void addToMain(Project project, TaskProvider<?> task) {
        project.getPluginManager().withPlugin("java", plugin -> {
            SourceDirectorySet java = project.getExtensions().getByType(SourceSetContainer.class).getByName("main").getJava();
            java.srcDir(task);
        });
    }
}
