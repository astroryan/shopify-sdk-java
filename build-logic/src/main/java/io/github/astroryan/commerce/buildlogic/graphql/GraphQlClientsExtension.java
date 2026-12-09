package io.github.astroryan.commerce.buildlogic.graphql;

import org.gradle.api.Action;
import org.gradle.api.NamedDomainObjectContainer;
import org.gradle.api.provider.Property;

/** The extension {@code graphQlClients} of the plugin {@code commerce.graphql-client}. */
public interface GraphQlClientsExtension {

    /**
     * The package of the classes all clients of the module share ({@code Selection}, {@code Arguments},
     * {@code Operation}, {@code Connection}). They are written once per module.
     */
    Property<String> getRuntimePackage();

    NamedDomainObjectContainer<GraphQlClientSpec> getClients();

    default void clients(Action<? super NamedDomainObjectContainer<GraphQlClientSpec>> action) {
        action.execute(getClients());
    }
}
