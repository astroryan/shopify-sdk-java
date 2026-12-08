package io.github.astroryan.commerce.buildlogic.openapi;

import org.gradle.api.Named;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;

/** One generated client of a module: an entry of {@code openApiClients { ... }}. */
public interface OpenApiClientSpec extends Named {

    /** The committed specification: one OpenAPI document, or a JSON array of fragments. */
    RegularFileProperty getSpec();

    /** Optional. A JSON merge patch applied to the normalised specification. */
    RegularFileProperty getOverrides();

    /** Optional. The platform's corrections. */
    Property<NormaliserRules> getRules();

    /** The package of the client class; API classes go to {@code .api}, models to {@code .model}. */
    Property<String> getPackageName();

    /** The simple name of the client class, for example {@code Cafe24AdminApi}. */
    Property<String> getClientName();
}
