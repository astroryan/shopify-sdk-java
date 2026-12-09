package io.github.astroryan.commerce.buildlogic.graphql;

import org.gradle.api.Named;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;

/** One generated client of a module: an entry of {@code graphQlClients { clients { ... } }}. */
public interface GraphQlClientSpec extends Named {

    /** The committed schema: an introspection result as JSON. */
    RegularFileProperty getSchema();

    /** The package of every generated class of this client. */
    Property<String> getPackageName();

    /** The prefix of the operation classes: {@code Admin} gives {@code AdminQueries} and {@code AdminMutations}. */
    Property<String> getClientName();

    /** Optional. The Java type of custom scalars by GraphQL name; a scalar without an entry is a {@code String}. */
    MapProperty<String, String> getScalars();

    /**
     * Optional. The name of a field directive with a {@code key} argument that makes a mutation
     * idempotent. A mutation whose description names the directive gets a method that sends it.
     */
    Property<String> getIdempotencyDirective();

    /** Optional. The name of the argument or input field that carries an idempotency key. */
    Property<String> getIdempotencyKeyArgument();

    /** Optional. The interface of the error objects in mutation payloads; such fields are always selected. */
    Property<String> getUserErrorInterface();
}
