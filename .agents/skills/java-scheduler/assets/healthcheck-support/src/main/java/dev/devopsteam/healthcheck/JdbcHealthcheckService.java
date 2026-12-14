/*
 * Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Conserve l'identité des jobs dans la base partagée, sans dépendance au métier.
 * Le catalogue et l'URL publique proviennent exclusivement de la configuration
 * du projet qui embarque ces sources. Les écritures sont réalisées hors des
 * transactions métier ; l'enregistrement distant est coordonné par le manager.
 */
public class JdbcHealthcheckService implements HealthcheckService {

    private static final Logger LOGGER = LoggerFactory.getLogger(JdbcHealthcheckService.class);
    private final JdbcTemplate jdbcTemplate;
    private final HealthcheckProperties properties;

    public JdbcHealthcheckService(JdbcTemplate jdbcTemplate, HealthcheckProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
    }

    /**
     * Accepte la répétition du même couple, mais refuse de réaffecter une identité
     * existante à un autre job. Les contraintes SQL arbitrent aussi les courses
     * entre processus ; aucune suppression ne crée de fenêtre sans mapping.
     */
    @Override
    public void setNameAndUuidMapping(String name, String uuid) {
        if (name == null || name.isBlank() || name.length() > 64) {
            throw new IllegalArgumentException("Le nom du healthcheck est invalide");
        }
        String normalizedUuid = normalizeUuid(uuid);
        Optional<String> existing = getUuidFromName(name);
        if (existing.isPresent()) {
            requireSameMapping(existing.get(), normalizedUuid);
            return;
        }
        try {
            jdbcTemplate.update(
                    "insert into scheduler_healthcheck (name, uuid_value) values (?, ?)",
                    name, normalizedUuid);
        } catch (DuplicateKeyException exception) {
            // Une autre instance peut avoir inséré le même couple depuis la lecture.
            // Hors transaction englobante, cette nouvelle lecture reste utilisable en PostgreSQL.
            Optional<String> concurrent = getUuidFromName(name);
            if (concurrent.isEmpty() || !normalizedUuid.equals(concurrent.get())) {
                throw new IllegalStateException("Conflit d'identité dans le registre des healthchecks",
                        HealthcheckExceptionLogUtils.diagnostic(exception));
            }
            // La lecture confirme une reprise réussie : un seul WARN sans détails SQL.
            HealthcheckExceptionLogUtils.recovered(LOGGER,
                    "Mapping de healthcheck concurrent réutilisé", exception);
        }
    }

    @Override
    public Optional<String> getUuidFromName(String name) {
        return jdbcTemplate.query(
                "select uuid_value from scheduler_healthcheck where name = ?",
                (resultSet, rowNumber) -> resultSet.getString(1), name).stream().findFirst();
    }

    @Override
    public Optional<String> getNameFromUuid(String uuid) {
        return jdbcTemplate.query(
                "select name from scheduler_healthcheck where uuid_value = ?",
                (resultSet, rowNumber) -> resultSet.getString(1), normalizeUuid(uuid)).stream().findFirst();
    }

    @Override
    public List<String> getAllInitialName() {
        return List.copyOf(properties.getNames());
    }

    @Override
    public String getBaseUrl(String uuid) {
        // Le contrat accepte l'UUID pour des applications ayant plusieurs URL publiques.
        // Le kit générique utilise une seule racine, sans suffixe pour éviter les doubles slashs.
        return properties.getPublicBaseUrl().toString().replaceAll("/+$", "");
    }

    private static void requireSameMapping(String existing, String expected) {
        if (!existing.equals(expected)) {
            throw new IllegalStateException("Le nom est déjà associé à une autre identité distante");
        }
    }

    private static String normalizeUuid(String uuid) {
        if (uuid == null) {
            throw new IllegalArgumentException("L'identité distante est invalide");
        }
        try {
            String normalized = UUID.fromString(uuid).toString();
            if (!normalized.equalsIgnoreCase(uuid)) {
                throw new IllegalArgumentException("L'identité distante est invalide");
            }
            return normalized;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("L'identité distante est invalide",
                    HealthcheckExceptionLogUtils.diagnostic(exception));
        }
    }
}
