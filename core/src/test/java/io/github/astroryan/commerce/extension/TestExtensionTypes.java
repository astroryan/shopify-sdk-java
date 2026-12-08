package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;

import java.util.List;

/** Named in {@code src/test/resources/META-INF/services}, as a platform module names its own. */
public class TestExtensionTypes implements ExtensionTypes {

    @Override
    public Platform platform() {
        return Platform.CAFE24;
    }

    @Override
    public List<Class<? extends PlatformExtension>> types() {
        return List.of(TestCafe24Product.class, TestCafe24Shop.class);
    }
}
