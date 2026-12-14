/*
 * Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Point d'intégration explicite des sources embarquées dans l'application.
 * Le verrou reste actif quand la supervision distante est désactivée ; aucun
 * client ni contrôle de configuration distante n'est alors construit.
 * Les beans peuvent être remplacés par les composants équivalents du projet.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(HealthcheckProperties.class)
@EnableAspectJAutoProxy(proxyTargetClass = true)
@Import({SchedulerInfrastructureConfiguration.class, HealthcheckConfiguration.EnabledConfiguration.class})
public class HealthcheckConfiguration {

    /** Isole la validation et les composants distants derrière leur activation explicite. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "devops.healthcheck", name = "enabled", havingValue = "true")
    static class EnabledConfiguration {

        EnabledConfiguration(HealthcheckProperties properties) {
            properties.validate();
        }

        @Bean
        @ConditionalOnMissingBean(HealthcheckService.class)
        HealthcheckService healthcheckService(DataSource dataSource, HealthcheckProperties properties) {
            return new JdbcHealthcheckService(new JdbcTemplate(dataSource), properties);
        }

        @Bean
        @ConditionalOnMissingBean(HealthcheckClient.class)
        HealthcheckClient healthcheckClient(HealthcheckProperties properties) {
            return new RestHealthcheckClient(properties);
        }

        @Bean
        @ConditionalOnMissingBean(HealthcheckManager.class)
        HealthcheckManager healthcheckManager(HealthcheckService service, HealthcheckClient client,
                HealthcheckProperties properties, LockProvider lockProvider) {
            return new HealthcheckManager(service, client, properties, lockProvider);
        }

        @Bean
        @ConditionalOnMissingBean(SchedulerInterceptor.class)
        SchedulerInterceptor schedulerInterceptor(HealthcheckService service, HealthcheckClient client) {
            return new SchedulerInterceptor(service, client);
        }

        @Bean
        @ConditionalOnMissingBean(HealthcheckController.class)
        HealthcheckController healthcheckController(HealthcheckService service,
                ApplicationEventPublisher publisher, HealthcheckProperties properties) {
            return new HealthcheckController(service, publisher, properties);
        }
    }
}
