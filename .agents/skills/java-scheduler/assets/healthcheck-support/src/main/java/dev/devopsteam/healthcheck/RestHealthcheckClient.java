/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Adaptateur du protocole checks/ping extrait du mécanisme initial.
 * Les appels ont des délais bornés et aucun intercepteur de journalisation ;
 * les erreurs sont expurgées de leur URL, de leurs headers et de leur corps.
 */
public class RestHealthcheckClient implements HealthcheckClient {
    private static final String MANAGED_LINK_PREFIX = "Relance du scheduler (GET authentifié) : ";

    private final HealthcheckProperties properties;
    private final RestTemplate restTemplate;

    public RestHealthcheckClient(HealthcheckProperties properties) {
        this(properties, createRestTemplate(properties));
    }

    /** Permet un transport simulé en test sans modifier le contrat réseau public. */
    public RestHealthcheckClient(HealthcheckProperties properties, RestTemplate restTemplate) {
        this.properties = Objects.requireNonNull(properties, "La configuration est requise.");
        properties.validate();
        this.restTemplate = Objects.requireNonNull(restTemplate, "Le transport HTTP est requis.");
    }

    @Override
    public List<RemoteHealthcheck> listChecks() {
        return guarded(() -> {
            ResponseEntity<ChecksResponse> response = restTemplate.exchange(
                    managementUri(), HttpMethod.GET, managementRequest(null), ChecksResponse.class);
            ChecksResponse body = requireBody(response);
            if (body.checks() == null) {
                throw new IllegalStateException("Le catalogue distant est incomplet.");
            }
            return List.copyOf(body.checks());
        });
    }

    @Override
    public RemoteHealthcheck createCheck(String name) {
        return guarded(() -> {
            ResponseEntity<RemoteHealthcheck> response = restTemplate.exchange(
                    managementUri(), HttpMethod.POST,
                    managementRequest(new CheckWrite(name, "")), RemoteHealthcheck.class);
            RemoteHealthcheck created = requireBody(response);
            created.uuid();
            return created;
        });
    }

    @Override
    public void updateLaunchUrl(RemoteHealthcheck check, String launchUrl) {
        guarded(() -> {
            String description = check.description() == null ? "" : check.description();
            // Le marqueur n'appartient qu'à cette intégration : les notes restent intactes.
            String notes = description.lines()
                    .filter(line -> !line.startsWith(MANAGED_LINK_PREFIX))
                    .collect(Collectors.joining("\n"));
            String managedLine = MANAGED_LINK_PREFIX + launchUrl;
            String updated = notes.isBlank() ? managedLine : notes + "\n" + managedLine;
            ResponseEntity<Void> response = restTemplate.exchange(managementUri(check.uuid()), HttpMethod.POST,
                    managementRequest(new CheckWrite(check.name(), updated)), Void.class);
            requireSuccess(response);
            return null;
        });
    }

    @Override
    public void ping(String uuid, PingPhase phase) {
        guarded(() -> {
            String canonicalUuid = canonicalUuid(uuid);
            String suffix = switch (Objects.requireNonNull(phase)) {
                case START -> "/start";
                case SUCCESS -> "";
                case FAILURE -> "/fail";
            };
            // La clé de gestion n'est jamais transmise aux URL de ping.
            requireSuccess(restTemplate.getForEntity(endpoint("/ping/" + canonicalUuid + suffix), Void.class));
            return null;
        });
    }

    private URI managementUri() {
        return endpoint("/api/v1/checks/");
    }

    private URI managementUri(String uuid) {
        return endpoint("/api/v1/checks/" + canonicalUuid(uuid));
    }

    private URI endpoint(String suffix) {
        String base = properties.getBaseUrl().toString().replaceAll("/+$", "");
        return UriComponentsBuilder.fromUriString(base + suffix).build().toUri();
    }

    private HttpEntity<?> managementRequest(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Api-Key", properties.getApiKey());
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private static String canonicalUuid(String uuid) {
        String canonical = UUID.fromString(uuid).toString();
        if (!canonical.equalsIgnoreCase(uuid)) {
            throw new IllegalArgumentException("L'identité du check est invalide.");
        }
        return canonical;
    }

    private static <T> T requireBody(ResponseEntity<T> response) {
        requireSuccess(response);
        if (response.getBody() == null) {
            throw new IllegalStateException("La réponse distante est vide ou invalide.");
        }
        return response.getBody();
    }

    private static void requireSuccess(ResponseEntity<?> response) {
        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new IllegalStateException("Le serveur de supervision n'a pas confirmé l'opération.");
        }
    }

    private static RestTemplate createRestTemplate(HealthcheckProperties properties) {
        properties.validate();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.toIntExact(properties.getConnectTimeout().toMillis()));
        factory.setReadTimeout(Math.toIntExact(properties.getReadTimeout().toMillis()));
        return new RestTemplate(factory);
    }

    private static <T> T guarded(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (RuntimeException failure) {
            // RestTemplate peut embarquer URL, corps et headers dans le message ou la cause.
            throw new IllegalStateException("Échec de communication avec le serveur de supervision ("
                    + failure.getClass().getSimpleName() + ").",
                    HealthcheckExceptionLogUtils.diagnostic(failure));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ChecksResponse(@JsonProperty("checks") List<RemoteHealthcheck> checks) {
    }

    /** N'envoie pas ping_url ni un UUID calculé dans les écritures de gestion. */
    private record CheckWrite(@JsonProperty("name") String name, @JsonProperty("desc") String description) {
    }
}
