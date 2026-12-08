package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;

import java.util.List;

/**
 * Declares the extension classes of one platform module, so that the SDK's JSON form can be read
 * back into them. A platform module names its implementation in
 * {@code META-INF/services/io.github.astroryan.commerce.extension.ExtensionTypes}.
 *
 * <p>Each class implements one or more of the entity interfaces of this package; a platform may
 * declare only one class per entity interface.
 */
public interface ExtensionTypes {

    Platform platform();

    List<Class<? extends PlatformExtension>> types();
}
