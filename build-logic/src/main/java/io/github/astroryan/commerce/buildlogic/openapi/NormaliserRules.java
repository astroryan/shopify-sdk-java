package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * The corrections one platform's specification needs before the common rules run.
 *
 * <p>A platform module implements this in its {@code build.gradle} and sets it on its
 * {@code openApiClients} entry. The document it receives is the raw specification (fragments already
 * merged into one document), so paths and schemas look as the platform published them.
 * {@link Specs} has the walks an implementation usually needs.
 */
public interface NormaliserRules {

    /** Corrects the document in place. Throw {@link SpecException} for a defect that cannot be repaired. */
    void apply(ObjectNode spec);
}
