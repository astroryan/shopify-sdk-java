package io.github.astroryan.commerce.shopify.config;

import org.springframework.beans.factory.annotation.Qualifier;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Qualifier of the {@code ObjectMapper} that the SDK reads and writes Shopify JSON with.
 * The SDK injects its mapper only through this qualifier, so it neither uses nor replaces the
 * {@code ObjectMapper} of the application.
 *
 * To replace the SDK's mapper, define a bean named {@value #BEAN_NAME} with this annotation.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD, ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Qualifier(ShopifyObjectMapper.BEAN_NAME)
public @interface ShopifyObjectMapper {

    String BEAN_NAME = "shopifyObjectMapper";
}
