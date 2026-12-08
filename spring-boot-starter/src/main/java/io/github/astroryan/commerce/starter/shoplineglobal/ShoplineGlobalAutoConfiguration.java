package io.github.astroryan.commerce.starter.shoplineglobal;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

/**
 * Auto-configuration for SHOPLINE global. It is considered only when the module
 * {@code commerce-sdk-shopline-global} is on the classpath, and registers no beans yet.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal")
public class ShoplineGlobalAutoConfiguration {
}
