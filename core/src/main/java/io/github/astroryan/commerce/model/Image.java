package io.github.astroryan.commerce.model;

/** @param url where the image is; a signed address carries its credential in the query, which {@link #toString} leaves out */
public record Image(String url, String altText) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
