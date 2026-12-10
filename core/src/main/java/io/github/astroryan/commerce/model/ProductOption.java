package io.github.astroryan.commerce.model;

import java.util.List;

/** An option of a product, such as "Size" with the values "S" and "M". */
public record ProductOption(String name, List<String> values) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public ProductOption {
        values = values == null ? List.of() : List.copyOf(values);
    }
}
