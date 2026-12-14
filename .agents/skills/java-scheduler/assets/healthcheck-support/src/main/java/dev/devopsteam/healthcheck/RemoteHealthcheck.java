/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.util.UUID;

/**
 * Projection des seuls champs nécessaires du serveur de supervision.
 * L'URL de ping peut donner un accès au check : ni le DTO ni ses erreurs ne la
 * révèlent dans leur représentation textuelle.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RemoteHealthcheck(
        @JsonProperty("name") String name,
        @JsonProperty("desc") String description,
        @JsonProperty("ping_url") String pingUrl) {

    /**
     * Extrait un UUID canonique du dernier segment, y compris avec un slash final.
     * Le format est contrôlé avant toute construction de chemin ou écriture SQL.
     */
    @JsonIgnore
    public String uuid() {
        try {
            if (pingUrl == null || pingUrl.isBlank()) {
                throw new IllegalArgumentException();
            }
            URI uri = URI.create(pingUrl);
            if (!uri.isAbsolute() || uri.getHost() == null
                    || !("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getUserInfo() != null || uri.getQuery() != null
                    || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
            String path = uri.getPath();
            while (path != null && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            String segment = path == null ? "" : path.substring(path.lastIndexOf('/') + 1);
            String canonical = UUID.fromString(segment).toString();
            if (!canonical.equalsIgnoreCase(segment)) {
                throw new IllegalArgumentException();
            }
            return canonical;
        } catch (IllegalArgumentException failure) {
            // La structure est utile au diagnostic, mais aucun message URI/UUID brut n'est conservé.
            throw new IllegalStateException("Le serveur a retourné une identité de check invalide.",
                    HealthcheckExceptionLogUtils.diagnostic(failure));
        }
    }

    @Override
    public String toString() {
        return "RemoteHealthcheck[contenu distant masqué]";
    }
}
