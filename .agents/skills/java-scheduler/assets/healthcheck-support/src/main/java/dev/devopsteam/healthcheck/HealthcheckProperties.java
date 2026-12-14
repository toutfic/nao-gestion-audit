/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration locale du mécanisme, sans accès aux paramètres d'un autre projet.
 * La supervision est désactivée par défaut ; ses paramètres ne sont exigés que
 * lors de son activation. Aucun accesseur textuel ne divulgue la clé d'API.
 */
@ConfigurationProperties(prefix = "devops.healthcheck")
public class HealthcheckProperties {
    /** Verrou technique distinct des noms des traitements métier. */
    public static final String REGISTRATION_LOCK_NAME = "_healthcheck_registration";

    private boolean enabled;
    private URI baseUrl;
    private URI publicBaseUrl;
    private String apiKey;
    private List<String> names = new ArrayList<>();
    private Duration connectTimeout = Duration.ofSeconds(2);
    private Duration readTimeout = Duration.ofSeconds(5);
    private Duration retryDelay = Duration.ofMinutes(5);
    private Duration registrationLockAtMostFor = Duration.ofMinutes(10);
    private String launchRole = "SCHEDULER_ADMIN";

    /**
     * Refuse une configuration active incohérente sans afficher les valeurs.
     * Un délai inférieur à la milliseconde deviendrait zéro dans le client HTTP,
     * ce qui signifierait une attente non bornée avec sa request factory.
     */
    public void validate() {
        if (!enabled) {
            return;
        }
        requireHttpRoot(baseUrl, "base-url");
        requireHttpRoot(publicBaseUrl, "public-base-url");
        if (apiKey == null || apiKey.isBlank()) {
            throw invalid("api-key doit être renseignée");
        }
        requireHttpTimeout(connectTimeout, "connect-timeout");
        requireHttpTimeout(readTimeout, "read-timeout");
        requirePositiveDuration(retryDelay, "retry-delay");
        requirePositiveDuration(registrationLockAtMostFor, "registration-lock-at-most-for");
        if (launchRole == null || launchRole.isBlank()) {
            throw invalid("launch-role doit être renseigné");
        }
        if (names == null) {
            throw invalid("names doit être une liste");
        }
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (name == null || name.isBlank() || !name.equals(name.strip())
                    || name.length() > 64 || REGISTRATION_LOCK_NAME.equals(name)
                    || !seen.add(name)) {
                throw invalid("names doit contenir des noms distincts, non réservés, de 1 à 64 caractères");
            }
        }
    }

    private static void requireHttpRoot(URI value, String property) {
        if (value == null || !value.isAbsolute() || value.getHost() == null
                || !("http".equalsIgnoreCase(value.getScheme())
                || "https".equalsIgnoreCase(value.getScheme()))
                || value.getUserInfo() != null || value.getQuery() != null
                || value.getFragment() != null) {
            throw invalid(property + " doit être une racine HTTP(S) absolue sans identifiants, query ou fragment");
        }
    }

    private static void requirePositiveDuration(Duration value, String property) {
        if (value == null || value.isNegative() || value.isZero()) {
            throw invalid(property + " doit être une durée strictement positive");
        }
    }

    private static void requireHttpTimeout(Duration value, String property) {
        requirePositiveDuration(value, property);
        try {
            long millis = value.toMillis();
            if (millis < 1 || millis > Integer.MAX_VALUE) {
                throw invalid(property + " doit être représentable en millisecondes positives sur 32 bits");
            }
        } catch (ArithmeticException failure) {
            throw new IllegalArgumentException(
                    "Configuration devops.healthcheck : " + property + " dépasse la capacité du client HTTP.",
                    HealthcheckExceptionLogUtils.diagnostic(failure));
        }
    }

    private static IllegalArgumentException invalid(String reason) {
        return new IllegalArgumentException("Configuration devops.healthcheck : " + reason + ".");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public URI getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(URI baseUrl) {
        this.baseUrl = baseUrl;
    }

    public URI getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(URI publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public List<String> getNames() {
        return names;
    }

    public void setNames(List<String> names) {
        this.names = names == null ? null : new ArrayList<>(names);
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public Duration getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(Duration readTimeout) {
        this.readTimeout = readTimeout;
    }

    public Duration getRetryDelay() {
        return retryDelay;
    }

    public void setRetryDelay(Duration retryDelay) {
        this.retryDelay = retryDelay;
    }

    public Duration getRegistrationLockAtMostFor() {
        return registrationLockAtMostFor;
    }

    public void setRegistrationLockAtMostFor(Duration registrationLockAtMostFor) {
        this.registrationLockAtMostFor = registrationLockAtMostFor;
    }

    public String getLaunchRole() {
        return launchRole;
    }

    public void setLaunchRole(String launchRole) {
        this.launchRole = launchRole;
    }
}
