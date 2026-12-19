package biblivre.login.audit;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Matches only when login audit is enabled and a real internal API key is configured.
 *
 * <p>Without both, {@link LoginAuditVerifyController} is not registered and its path is not mapped.
 */
public class LoginAuditVerifyEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        var environment = context.getEnvironment();

        boolean enabled = environment.getProperty("login-audit.enabled", Boolean.class, false);

        return enabled
                && LoginAuditApiKey.isConfigured(
                        environment.getProperty(LoginAuditApiKey.PROPERTY));
    }
}
