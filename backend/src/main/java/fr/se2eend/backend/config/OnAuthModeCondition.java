package fr.se2eend.backend.config;

import org.jspecify.annotations.NonNull;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.Map;

/**
 * Backs {@link ConditionalOnAuthMode}.
 */
class OnAuthModeCondition extends SpringBootCondition {

    @Override
    @NonNull
    public ConditionOutcome getMatchOutcome(@NonNull ConditionContext context, @NonNull AnnotatedTypeMetadata metadata) {
        Map<String, Object> attributes = metadata.getAnnotationAttributes(ConditionalOnAuthMode.class.getName());
        if (attributes == null) {
            return ConditionOutcome.noMatch("@ConditionalOnAuthMode not found");
        }
        AuthMode expected = (AuthMode) attributes.get("value");
        AuthMode actual = AuthMode.from(context.getEnvironment());
        String message = "auth mode is " + actual + ", required " + expected;
        return actual == expected ? ConditionOutcome.match(message) : ConditionOutcome.noMatch(message);
    }
}
