package dev.devopsteam.healthcheck;

import java.util.UUID;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * Fournit une base propre par scénario, partageable par plusieurs instances de test.
 * Le schéma livré est exécuté ici explicitement, sans base ou migration distante.
 * Les doublures des tests sont uniquement des interfaces : la ressource Mockito
 * sélectionne des proxys JDK pour éviter l'attachement d'un agent à la JVM.
 */
final class HealthcheckTestDatabase {

    private HealthcheckTestDatabase() {
    }

    static DataSource create() {
        DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:healthcheck_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("db/healthcheck-schema.sql")).execute(source);
        return source;
    }

    static JdbcTemplateLockProvider lockProvider(DataSource source) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(source))
                .usingDbTime()
                .build());
    }
}
