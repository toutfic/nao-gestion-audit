/*
 * Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Active les crons et leur coordination sur la base partagée entre instances.
 * L'horloge de la base réduit la dépendance aux horloges des nœuds. L'ordre
 * ShedLock précède celui de la supervision pour exclure les tentatives refusées.
 * Dans une application déjà équipée, fusionner cette configuration avec l'existante.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT1H", order = Ordered.LOWEST_PRECEDENCE - 1)
public class SchedulerInfrastructureConfiguration {

    @Bean
    @ConditionalOnMissingBean(LockProvider.class)
    LockProvider healthcheckLockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
