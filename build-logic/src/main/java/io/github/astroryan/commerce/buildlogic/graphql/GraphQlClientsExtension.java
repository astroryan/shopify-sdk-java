package io.github.astroryan.commerce.buildlogic.graphql;

import org.gradle.api.Action;
import org.gradle.api.NamedDomainObjectContainer;

/**
 * The extension {@code graphQlClients} of the plugin {@code commerce.graphql-client}. The classes all
 * generated clients share ({@code Selection}, {@code Arguments}, {@code Operation}, {@code Connection})
 * are in the core, in {@code io.github.astroryan.commerce.graphql}; a module that applies the plugin
 * depends on the core.
 */
public interface GraphQlClientsExtension {

    NamedDomainObjectContainer<GraphQlClientSpec> getClients();

    default void clients(Action<? super NamedDomainObjectContainer<GraphQlClientSpec>> action) {
        action.execute(getClients());
    }
}
