package io.github.astroryan.commerce.model;

/** A place that holds inventory: a location or a warehouse. */
public record Location(String id, String name) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
