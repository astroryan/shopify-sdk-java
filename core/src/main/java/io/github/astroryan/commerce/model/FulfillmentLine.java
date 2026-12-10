package io.github.astroryan.commerce.model;

/**
 * A part of an order line that is shipped.
 *
 * @param orderLineId the ID of the {@link OrderLine}
 * @param quantity how many units of the line; null means all of them
 */
public record FulfillmentLine(String orderLineId, Integer quantity) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
