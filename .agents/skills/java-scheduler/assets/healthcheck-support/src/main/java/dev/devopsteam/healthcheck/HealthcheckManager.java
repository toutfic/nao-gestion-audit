/*
 * Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Rapproche le catalogue local des checks distants et conserve leurs identités.
 * Une panne de supervision ne bloque pas le démarrage métier : la tâche interne
 * réessaie avec des appels HTTP bornés. Son verrou programmatique est volontaire :
 * ce bootstrap ne peut pas dépendre d'un healthcheck qu'il est en train de créer.
 */
public class HealthcheckManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(HealthcheckManager.class);
    private final HealthcheckService service;
    private final HealthcheckClient client;
    private final HealthcheckProperties properties;
    private final LockProvider lockProvider;

    public HealthcheckManager(HealthcheckService service, HealthcheckClient client,
            HealthcheckProperties properties, LockProvider lockProvider) {
        this.service = service;
        this.client = client;
        this.properties = properties;
        this.lockProvider = lockProvider;
    }

    /** Le contexte est prêt : les proxys et les repositories peuvent être utilisés. */
    @EventListener
    public void onContextRefreshed(ContextRefreshedEvent event) {
        registerAll();
    }

    /**
     * Réessaie l'enregistrement sous un verrou partagé distinct des jobs métier.
     * Le TTL doit couvrir la totalité des appels bornés du catalogue ; son
     * expiration ne constitue pas une garantie d'unicité distante permanente.
     * Le début et la fin tracent un cycle de réconciliation, même si le catalogue
     * est vide, en erreur ou déjà pris en charge par une autre instance. Cette
     * exception de bootstrap acquiert son verrou dans la méthode, contrairement
     * aux jobs métier dont l'interception peut ignorer l'appel avant son entrée.
     */
    @Scheduled(fixedDelayString = "${devops.healthcheck.retry-delay:PT5M}")
    public void registerAll() {
        LOGGER.info("Début du scheduler {} [executionId={}]", HealthcheckProperties.REGISTRATION_LOCK_NAME, SchedulerExecutionTrace.begin());
        SimpleLock registrationLock = null;
        try {
            // Le démarrage applicatif et les appels directs doivent conserver la même frontière.
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new IllegalStateException("Le scheduler doit être exécuté hors transaction");
            }
            List<String> names = service.getAllInitialName();
            if (names.isEmpty()) {
                return;
            }
            Optional<SimpleLock> acquired = lockProvider.lock(new LockConfiguration(
                    Instant.now(), HealthcheckProperties.REGISTRATION_LOCK_NAME,
                    properties.getRegistrationLockAtMostFor(), Duration.ZERO));
            if (acquired.isEmpty()) {
                return;
            }
            registrationLock = acquired.get();
            List<RemoteHealthcheck> remoteChecks = new ArrayList<>(client.listChecks());
            for (String name : names) {
                registerOne(name, remoteChecks);
            }
        } catch (RuntimeException exception) {
            // Le prochain cycle constitue l'alternative ; le diagnostic expurge les données HTTP/SQL.
            HealthcheckExceptionLogUtils.recovered(LOGGER,
                    "Enregistrement des healthchecks différé", exception);
        } finally {
            if (registrationLock != null) {
                try {
                    registrationLock.unlock();
                } catch (RuntimeException exception) {
                    HealthcheckExceptionLogUtils.recovered(LOGGER,
                            "Libération du verrou d'enregistrement différée", exception);
                }
            }
            LOGGER.info("Fin du scheduler {} [executionId={}]", HealthcheckProperties.REGISTRATION_LOCK_NAME, SchedulerExecutionTrace.end());
        }
    }

    private void registerOne(String name, List<RemoteHealthcheck> remoteChecks) {
        try {
            List<RemoteHealthcheck> matches = remoteChecks.stream()
                    .filter(check -> name.equals(check.name())).toList();
            Optional<String> previousUuid = service.getUuidFromName(name);
            RemoteHealthcheck check = resolveCheck(name, previousUuid, matches);
            if (matches.isEmpty()) {
                remoteChecks.add(check);
            }
            String uuid = check.uuid();
            service.setNameAndUuidMapping(name, uuid);
            String launchUrl = service.getBaseUrl(uuid) + HealthcheckController.BASE_PATH + "/" + uuid + "/launch";
            client.updateLaunchUrl(check, launchUrl);
        } catch (RuntimeException exception) {
            // Une erreur sur un nom ne doit pas empêcher l'intégration des autres.
            HealthcheckExceptionLogUtils.recovered(LOGGER,
                    "Enregistrement d'un healthcheck différé", exception);
        }
    }

    private RemoteHealthcheck resolveCheck(String name, Optional<String> previousUuid,
            List<RemoteHealthcheck> matches) {
        if (previousUuid.isPresent()) {
            return matches.stream().filter(check -> previousUuid.get().equals(check.uuid()))
                    .findFirst().orElseThrow(() -> new IllegalStateException(
                            "Le mapping local et le catalogue distant doivent être rapprochés"));
        }
        if (matches.size() > 1) {
            throw new IllegalStateException("Plusieurs checks distants portent le même nom");
        }
        return matches.isEmpty() ? client.createCheck(name) : matches.get(0);
    }
}
