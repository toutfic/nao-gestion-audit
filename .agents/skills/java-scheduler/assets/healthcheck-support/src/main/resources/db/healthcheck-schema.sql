-- Copyright (C) 2019 - 2026 CALINFO
-- SPDX-License-Identifier: GPL-3.0-or-later

-- Schéma de référence PostgreSQL/H2 à intégrer à une migration versionnée du projet.
-- Ce chemin db/ empêche son exécution automatique par l'initialisation Spring Boot.
-- Les instances doivent partager ces tables ; une base locale par instance annule le verrou.
CREATE TABLE shedlock (
    name VARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at TIMESTAMP(3) NOT NULL,
    locked_by VARCHAR(255) NOT NULL
);

-- Les deux contraintes empêchent d'associer un même check à plusieurs jobs ou inversement.
-- L'identité est conservée au redémarrage ; une suppression distante nécessite un rapprochement
-- explicite plutôt qu'une réaffectation silencieuse qui modifierait l'historique du traitement.
CREATE TABLE scheduler_healthcheck (
    name VARCHAR(64) NOT NULL PRIMARY KEY,
    uuid_value VARCHAR(36) NOT NULL UNIQUE
);
