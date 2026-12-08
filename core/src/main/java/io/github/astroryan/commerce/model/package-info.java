/**
 * The unified model: entities, requests, queries and their value types (design section 5).
 *
 * <p>Common rules: an identifier is a {@code String} exactly as the platform's API uses it; money is
 * {@link io.github.astroryan.commerce.model.Money}; a time is an {@code Instant}; every enum has
 * {@code UNKNOWN}, and the platform's raw value is in the extension; a field the platform does not
 * have is {@code null}; a list is never {@code null} on an entity. Entities and requests are
 * immutable and can be written and read with the SDK's JSON mapper.
 */
package io.github.astroryan.commerce.model;
