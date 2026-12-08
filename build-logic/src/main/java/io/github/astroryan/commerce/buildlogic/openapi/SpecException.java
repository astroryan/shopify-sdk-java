package io.github.astroryan.commerce.buildlogic.openapi;

import java.util.List;

/** A specification the normaliser refuses. The message lists every defect found, one per line. */
public class SpecException extends RuntimeException {

    public SpecException(String message) {
        super(message);
    }

    static void throwIfAny(String heading, List<String> defects) {
        if (!defects.isEmpty()) {
            throw new SpecException(heading + ":\n  " + String.join("\n  ", defects));
        }
    }
}
