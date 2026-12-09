package io.github.astroryan.commerce.starter;

import io.github.astroryan.commerce.Platform;
import org.springframework.context.annotation.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Matches when at least one of the named platforms is active in this application: its module is on
 * the classpath and its configuration under {@code commerce.<platform key>.*} is present.
 * {@link CommercePlatformCondition} has the rule.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Conditional(CommercePlatformCondition.class)
public @interface ConditionalOnCommercePlatform {

    /** The platforms; none named means any of the four. */
    Platform[] value() default {};
}
