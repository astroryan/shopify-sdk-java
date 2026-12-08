package io.github.astroryan.commerce.starter.shoplineasia;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

/**
 * Auto-configuration for SHOPLINE Asia. It is considered only when the module
 * {@code commerce-sdk-shopline-asia} is on the classpath, and registers no beans yet.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shoplineasia.ShoplineAsia")
public class ShoplineAsiaAutoConfiguration {
}
