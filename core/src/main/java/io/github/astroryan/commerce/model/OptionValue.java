package io.github.astroryan.commerce.model;

/** The value a variant has for one option of its product: name "Size", value "M". */
public record OptionValue(String name, String value) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
