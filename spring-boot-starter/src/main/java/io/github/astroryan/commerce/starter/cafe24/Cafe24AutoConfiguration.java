package io.github.astroryan.commerce.starter.cafe24;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;

/**
 * Auto-configuration for Cafe24. It is considered only when the module
 * {@code commerce-sdk-cafe24} is on the classpath, and registers no beans yet.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.cafe24.Cafe24")
public class Cafe24AutoConfiguration {
}
