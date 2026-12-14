/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.util.List;
import java.util.Optional;

/**
 * Sépare le registre durable et les choix de l'application du protocole distant.
 * Le même mapping sert aux pings et à la relance ; il doit être partagé entre
 * les instances et conservé après leur redémarrage.
 */
public interface HealthcheckService {
    /** Enregistre l'association sans supprimer préalablement un mapping visible. */
    void setNameAndUuidMapping(String name, String uuid);

    /** Résout le nom utilisé par l'annotation vers l'identité distante. */
    Optional<String> getUuidFromName(String name);

    /** Résout l'identité reçue par le contrôleur vers le nom du listener. */
    Optional<String> getNameFromUuid(String uuid);

    /** Déclare les jobs actifs : aucune découverte implicite des annotations. */
    List<String> getAllInitialName();

    /** Fournit la racine publique de l'application, chemin de contexte compris. */
    String getBaseUrl(String uuid);
}
