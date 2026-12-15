package fr.se2eend.backend.config;

import org.springframework.context.annotation.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Registers the annotated component only in the given authentication mode.
 * <p>
 * The mode is read with {@link AuthMode#from}, the same rule as everywhere else: blank or absent
 * means {@link AuthMode#OIDC}, case-insensitive, surrounding spaces ignored. An unknown value
 * fails the startup.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@Documented
@Conditional(OnAuthModeCondition.class)
public @interface ConditionalOnAuthMode {

    /** Mode in which the component is registered. */
    AuthMode value();
}
