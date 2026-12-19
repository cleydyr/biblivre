package biblivre.login.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import biblivre.core.schemas.SchemaBO;
import biblivre.login.LoginBO;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class LoginAuditVerifyControllerRegistrationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withInitializer(
                            context -> {
                                context.getBeanFactory()
                                        .registerSingleton("loginBO", mock(LoginBO.class));
                                context.getBeanFactory()
                                        .registerSingleton("schemaBO", mock(SchemaBO.class));
                            })
                    .withUserConfiguration(LoginAuditVerifyController.class);

    @Test
    void registersControllerWhenLoginAuditIsEnabledAndARealApiKeyIsConfigured() {
        contextRunner
                .withPropertyValues(
                        "login-audit.enabled=true", "login-audit.api-key=configured-internal-key")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            assertThat(context).hasSingleBean(LoginAuditVerifyController.class);
                        });
    }

    @Test
    void doesNotRegisterControllerWhenApiKeyIsUnset() {
        contextRunner
                .withPropertyValues("login-audit.enabled=true")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            assertThat(context).doesNotHaveBean(LoginAuditVerifyController.class);
                        });
    }

    @Test
    void doesNotRegisterControllerWhenApiKeyIsBlank() {
        contextRunner
                .withPropertyValues("login-audit.enabled=true", "login-audit.api-key=")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            assertThat(context).doesNotHaveBean(LoginAuditVerifyController.class);
                        });
    }

    @Test
    void doesNotRegisterControllerWhenApiKeyIsTheInsecureDefault() {
        contextRunner
                .withPropertyValues(
                        "login-audit.enabled=true",
                        "login-audit.api-key=" + LoginAuditApiKeys.INSECURE_DEFAULT_API_KEY)
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            assertThat(context).doesNotHaveBean(LoginAuditVerifyController.class);
                        });
    }

    @Test
    void doesNotRegisterControllerWhenLoginAuditIsDisabled() {
        contextRunner
                .withPropertyValues(
                        "login-audit.enabled=false", "login-audit.api-key=configured-internal-key")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            assertThat(context).doesNotHaveBean(LoginAuditVerifyController.class);
                        });
    }

    @Test
    void applicationYmlDoesNotFallBackToAHardcodedInternalApiKey() throws Exception {
        String applicationYml = Files.readString(Path.of("src/main/resources/application.yml"));

        assertThat(applicationYml).doesNotContain("dev-internal-key");
        assertThat(applicationYml).contains("LOGIN_AUDIT_INTERNAL_API_KEY:");
    }
}
