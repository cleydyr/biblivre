package biblivre.login.audit;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Registers the login-audit verify endpoint only when login audit is enabled and a real internal
 * API key is configured.
 */
public class LoginAuditVerifyEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        boolean enabled =
                context.getEnvironment().getProperty("login-audit.enabled", Boolean.class, false);
        String apiKey = context.getEnvironment().getProperty("login-audit.api-key", "");

        return enabled && LoginAuditApiKeys.isUsable(apiKey);
    }
}
