/*
 * Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Conserve le lien GET de relance et le traduit en événement métier local.
 * Le principal et le rôle Servlet sont fournis par l'authentification du projet ;
 * sans cet adaptateur, la relance est refusée. L'UUID seul n'autorise jamais le job.
 */
@RestController
@RequestMapping(HealthcheckController.BASE_PATH)
@ConditionalOnProperty(prefix = "devops.healthcheck", name = "enabled", havingValue = "true")
public class HealthcheckController {

    private static final Logger LOGGER = LoggerFactory.getLogger(HealthcheckController.class);
    public static final String BASE_PATH = "/healthchecks";

    private final HealthcheckService service;
    private final ApplicationEventPublisher eventPublisher;
    private final HealthcheckProperties properties;

    public HealthcheckController(HealthcheckService service, ApplicationEventPublisher eventPublisher,
            HealthcheckProperties properties) {
        this.service = service;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    /**
     * Vérifie les droits avant de résoudre l'UUID, puis publie la demande.
     * Le 204 accuse réception ; un listener asynchrone peut terminer plus tard.
     * Le listener doit appeler le bean scheduler injecté, afin de garder son verrou.
     */
    @GetMapping("/{uuid}/launch")
    public ResponseEntity<Void> launch(@PathVariable("uuid") String uuid, HttpServletRequest request) {
        if (request.getUserPrincipal() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!request.isUserInRole(properties.getLaunchRole())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        String normalizedUuid;
        try {
            normalizedUuid = UUID.fromString(uuid).toString();
            if (!normalizedUuid.equalsIgnoreCase(uuid)) {
                return ResponseEntity.notFound().build();
            }
        } catch (IllegalArgumentException exception) {
            HealthcheckExceptionLogUtils.handled(LOGGER,
                    "Identité de relance rejetée : UUID invalide", exception);
            return ResponseEntity.notFound().build();
        }
        Optional<String> name = service.getNameFromUuid(normalizedUuid);
        if (name.isEmpty() || !service.getAllInitialName().contains(name.get())) {
            // Un ancien mapping ne suffit pas à rendre relançable un job désactivé.
            return ResponseEntity.notFound().build();
        }
        eventPublisher.publishEvent(new HealthcheckEvent(name.get()));
        return ResponseEntity.noContent().build();
    }
}
