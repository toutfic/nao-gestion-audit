/*
 * Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import net.javacrumbs.shedlock.core.LockAssert;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Mesure uniquement une exécution qui détient déjà son verrou distribué.
 * L'advisor ShedLock précède cet aspect : un concurrent ignoré ne produit donc
 * aucun faux cycle de supervision. Les pannes de registre ou de réseau restent
 * séparées de l'exception et du résultat du traitement métier.
 */
@Aspect
@Order(Ordered.LOWEST_PRECEDENCE)
public class SchedulerInterceptor {

    private static final Logger LOGGER = LoggerFactory.getLogger(SchedulerInterceptor.class);
    private final HealthcheckService service;
    private final HealthcheckClient client;

    public SchedulerInterceptor(HealthcheckService service, HealthcheckClient client) {
        this.service = service;
        this.client = client;
    }

    /** Préserve aussi le retour pour ne pas tronquer une future évolution de signature. */
    @Around(value = "@annotation(healthcheckScheduler)", argNames = "joinPoint,healthcheckScheduler")
    public Object around(ProceedingJoinPoint joinPoint, HealthcheckScheduler healthcheckScheduler) throws Throwable {
        LockAssert.assertLocked();
        notifySafely(healthcheckScheduler.value(), PingPhase.START);
        try {
            Object result = joinPoint.proceed();
            notifySafely(healthcheckScheduler.value(), PingPhase.SUCCESS);
            return result;
        } catch (Throwable exception) {
            notifySafely(healthcheckScheduler.value(), PingPhase.FAILURE);
            throw exception;
        }
    }

    private void notifySafely(String name, PingPhase phase) {
        try {
            service.getUuidFromName(name).ifPresentOrElse(
                    uuid -> client.ping(uuid, phase),
                    () -> LOGGER.warn("Notification de supervision différée : mapping indisponible"));
        } catch (RuntimeException exception) {
            // Le métier poursuit son cycle ; le diagnostic ne reprend aucune URL de ping.
            HealthcheckExceptionLogUtils.recovered(LOGGER,
                    "Notification de supervision différée", exception);
        }
    }
}
