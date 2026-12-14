/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.util.List;

/**
 * Frontière avec le serveur distant, substituable par un client simulé en test.
 * Aucune méthode ne porte le traitement métier ni la persistance des mappings.
 */
public interface HealthcheckClient {
    List<RemoteHealthcheck> listChecks();

    RemoteHealthcheck createCheck(String name);

    /** Préserve les notes opérateur en remplaçant seulement la ligne gérée du lien. */
    void updateLaunchUrl(RemoteHealthcheck check, String launchUrl);

    void ping(String uuid, PingPhase phase);
}
