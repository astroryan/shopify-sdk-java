package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;

/**
 * The fields of one platform for one unified entity, as a typed object (design section 6).
 *
 * <p>A platform module has at most one class per platform and entity, for example
 * {@code Cafe24Product implements ProductExtension}. The same class is used on create, on update and
 * on read. An extension class is immutable with a builder, all its fields are nullable, a read-only
 * field has no builder method, and the SDK's JSON mapper must be able to write and read it.
 * {@link #platform()} is not a JSON property.
 */
public interface PlatformExtension {

    Platform platform();
}
