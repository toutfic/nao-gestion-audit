package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.Map;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

/**
 * Vérifie l'import réellement livré au projet cible, en complément des tests d'aspects.
 * Désactiver la supervision ne doit jamais désactiver la coordination des schedulers.
 */
class HealthcheckConfigurationTest {

    @Test
    void gardeLeVerrouSansConstruireDeClientDistantQuandLaSupervisionEstDesactivee() {
        try (AnnotationConfigApplicationContext context = context(Map.of(), null)) {
            assertThat(context.getBeansOfType(LockProvider.class)).hasSize(1);
            assertThat(context.getBeansOfType(HealthcheckClient.class)).isEmpty();
            assertThat(context.getBeansOfType(HealthcheckManager.class)).isEmpty();
            assertThat(context.getBeansOfType(SchedulerInterceptor.class)).isEmpty();
        }
    }

    @Test
    void lexempleLivreDemarreSansVariablesExternesQuandLaSupervisionEstDesactivee() throws Exception {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            // Retirer les sources par leur nom évite de lire une configuration personnelle.
            // Le test protège le vrai YAML distribué contre les placeholders sans défaut.
            var sources = context.getEnvironment().getPropertySources();
            sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            for (var source : new YamlPropertySourceLoader().load("exemple-livre",
                    new FileSystemResource("examples/application-example.yml"))) {
                sources.addLast(source);
            }
            context.registerBean(DataSource.class, HealthcheckTestDatabase::create);
            context.register(HealthcheckConfiguration.class);
            context.refresh();

            HealthcheckProperties properties = context.getBean(HealthcheckProperties.class);
            assertThat(properties.isEnabled()).isFalse();
            assertThat(properties.getBaseUrl()).isNull();
            assertThat(properties.getPublicBaseUrl()).isNull();
            assertThat(context.getBeansOfType(LockProvider.class)).hasSize(1);
            assertThat(context.getBeansOfType(HealthcheckClient.class)).isEmpty();
            assertThat(context.getBeansOfType(HealthcheckManager.class)).isEmpty();
            assertThat(context.getBeansOfType(SchedulerInterceptor.class)).isEmpty();
        }
    }

    @Test
    void importeUneChaineCompleteSansAppelerLeReseauPourUnCatalogueVide() {
        HealthcheckClient simulatedClient = mock(HealthcheckClient.class);
        Map<String, Object> properties = Map.of(
                "devops.healthcheck.enabled", "true",
                "devops.healthcheck.base-url", "https://monitor.invalid",
                "devops.healthcheck.public-base-url", "https://application.invalid",
                "devops.healthcheck.api-key", "cle-factice-du-test");

        try (AnnotationConfigApplicationContext context = context(properties, simulatedClient)) {
            assertThat(context.getBeansOfType(HealthcheckService.class)).hasSize(1);
            assertThat(context.getBeansOfType(HealthcheckClient.class)).containsValue(simulatedClient).hasSize(1);
            assertThat(context.getBeansOfType(HealthcheckController.class)).hasSize(1);
            assertThat(context.getBeansOfType(HealthcheckManager.class)).hasSize(1);
            assertThat(context.getBeansOfType(SchedulerInterceptor.class)).hasSize(1);
            verifyNoInteractions(simulatedClient);
        }
    }

    private static AnnotationConfigApplicationContext context(Map<String, Object> properties,
            HealthcheckClient client) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("scenario", properties));
        context.registerBean(DataSource.class, HealthcheckTestDatabase::create);
        if (client != null) {
            context.registerBean(HealthcheckClient.class, () -> client);
        }
        context.register(HealthcheckConfiguration.class);
        context.refresh();
        return context;
    }
}
