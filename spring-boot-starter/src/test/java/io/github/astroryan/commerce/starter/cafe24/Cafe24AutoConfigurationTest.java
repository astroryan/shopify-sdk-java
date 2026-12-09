package io.github.astroryan.commerce.starter.cafe24;

import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.webhook.Cafe24WebhookVerifier;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.CommerceAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class Cafe24AutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(CommerceAutoConfiguration.class, Cafe24AutoConfiguration.class));

    @Configuration(proxyBeanMethods = false)
    static class RuntimeOfTheApplication {
        @Bean(destroyMethod = "close")
        CommerceRuntime commerceRuntime() {
            return CommerceRuntime.builder().build();
        }
    }

    @Test
    void theAppOfThePropertiesBecomesTheEntryClassItsAdapterAndItsVerifier() {
        runner.withUserConfiguration(RuntimeOfTheApplication.class)
            .withPropertyValues("commerce.cafe24.client-id=app-id", "commerce.cafe24.client-secret=app-secret",
                "commerce.cafe24.scopes=read_product,write_order", "commerce.cafe24.redirect-uri=https://app.example/callback",
                "commerce.cafe24.webhook-key=webhook-key", "commerce.cafe24.front-api-key=front-key")
            .run(context -> {
                Cafe24App app = context.getBean(Cafe24App.class);
                assertThat(app.clientId()).isEqualTo("app-id");
                assertThat(app.scopes()).containsExactly("read_product", "write_order");
                assertThat(app.redirectUri()).isEqualTo("https://app.example/callback");
                assertThat(app.webhookKey()).isEqualTo("webhook-key");
                assertThat(app.frontApiKey()).isEqualTo("front-key");
                assertThat(context.getBean(Cafe24.class).app()).isSameAs(app);
                assertThat(context).hasSingleBean(Cafe24WebhookVerifier.class);
                // The runtime is the application's; the common configuration adds none beside it
                assertThat(context).hasSingleBean(CommerceRuntime.class);
                assertThat(context).hasBean("commerceRuntime").doesNotHaveBean("commerceTokenStore");

                CommerceAdapter adapter = context.getBean(CommerceAdapter.class);
                assertThat(adapter.platform()).isEqualTo(Platform.CAFE24);
                StoreRef mall = StoreRef.of(Platform.CAFE24, "acmemall");
                assertThat(Commerce.of(adapter).client(mall).store()).isEqualTo(mall);
                assertThat(context.getBean(Cafe24Properties.class).toString()).doesNotContain("app-secret", "webhook-key", "front-key");
            });
    }

    @Test
    void withoutAClientIdThereIsNoCafe24Bean() {
        runner.withUserConfiguration(RuntimeOfTheApplication.class).run(context -> {
            assertThat(context).doesNotHaveBean(Cafe24.class);
            assertThat(context).doesNotHaveBean(CommerceAdapter.class);
            assertThat(context).doesNotHaveBean(Cafe24Properties.class);
        });
    }

    @Test
    void withoutARuntimeOfTheApplicationCafe24RunsOnTheCommonRuntime() {
        runner.withPropertyValues("commerce.cafe24.client-id=app-id", "commerce.cafe24.client-secret=app-secret")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(Cafe24.class);
                assertThat(context).hasSingleBean(CommerceRuntime.class);
                assertThat(context.getBean(CommerceRuntime.class).tokenStore()).isSameAs(context.getBean(TokenStore.class));
                assertThat(context.getBean(Commerce.class).platforms()).containsExactly(Platform.CAFE24);
            });
    }
}
