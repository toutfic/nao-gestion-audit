package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Vérifie la durabilité et l'unicité du registre, nécessaires aux relances après redémarrage. */
class JdbcHealthcheckServiceTest {

    private static final String UUID_A = "50f54006-758b-4b69-bf0b-098b112364d2";
    private static final String UUID_B = "eccbc926-ee2b-43fc-8d57-42128570d345";

    @Test
    void conserveLeMappingEntreDeuxInstancesEtRendLesEcrituresIdempotentes() {
        DataSource database = HealthcheckTestDatabase.create();
        HealthcheckProperties properties = new HealthcheckProperties();
        properties.setNames(List.of("COMMANDES_EXPORT"));
        properties.setPublicBaseUrl(URI.create("https://application.invalid/"));
        JdbcHealthcheckService first = new JdbcHealthcheckService(new JdbcTemplate(database), properties);

        first.setNameAndUuidMapping("COMMANDES_EXPORT", UUID_A);
        first.setNameAndUuidMapping("COMMANDES_EXPORT", UUID_A);

        // Un nouveau service sur la même base représente un redémarrage ou un autre nœud.
        JdbcHealthcheckService second = new JdbcHealthcheckService(new JdbcTemplate(database), properties);
        assertThat(second.getUuidFromName("COMMANDES_EXPORT")).contains(UUID_A);
        assertThat(second.getNameFromUuid(UUID_A)).contains("COMMANDES_EXPORT");
        assertThat(second.getUuidFromName("INCONNU")).isEmpty();
        assertThat(second.getAllInitialName()).containsExactly("COMMANDES_EXPORT");
        assertThat(second.getBaseUrl(UUID_A)).isEqualTo("https://application.invalid");
        assertThat(new JdbcTemplate(database).queryForObject(
                "select count(*) from scheduler_healthcheck", Integer.class)).isEqualTo(1);
    }

    @Test
    void refuseQueDeuxNomsPartagentUnUuidSansDetruireLeMappingExistant() {
        DataSource database = HealthcheckTestDatabase.create();
        JdbcHealthcheckService registry = new JdbcHealthcheckService(
                new JdbcTemplate(database), new HealthcheckProperties());
        registry.setNameAndUuidMapping("COMMANDES_EXPORT", UUID_A);

        assertThatThrownBy(() -> registry.setNameAndUuidMapping("STOCKS_IMPORT", UUID_A))
                .isInstanceOf(IllegalStateException.class);

        assertThat(registry.getUuidFromName("COMMANDES_EXPORT")).contains(UUID_A);
        assertThat(registry.getUuidFromName("STOCKS_IMPORT")).isEmpty();
        registry.setNameAndUuidMapping("STOCKS_IMPORT", UUID_B);
        assertThat(registry.getNameFromUuid(UUID_B)).contains("STOCKS_IMPORT");
    }
}
