package com.calinfo.naoaudit.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

/**
 * Transporte la langue de WorkspaceView jusqu'à Keycloak. Sur l'instance de formation, le thème
 * peut aussi proposer un nom fictif. Keycloak affiche toujours son formulaire et valide la connexion.
 */
@Slf4j
final class WorkspaceAuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {
    private static final Set<String> TRAINING_ACCOUNTS = Set.of(
            "registry", "division-head", "team-leader", "auditor", "committee", "auditee", "admin");
    private final ClientRegistrationRepository clients;
    private final boolean trainingSignIn;
    private final OAuth2AuthorizationRequestResolver standard;
    private final OAuth2AuthorizationRequestResolver french;
    private final OAuth2AuthorizationRequestResolver english;

    WorkspaceAuthorizationRequestResolver(ClientRegistrationRepository clients, boolean trainingSignIn) {
        this.clients = clients;
        this.trainingSignIn = trainingSignIn;
        standard = create(null, null);
        french = create("fr", null);
        english = create("en", null);
    }

    private OAuth2AuthorizationRequestResolver create(@Nullable String language, @Nullable String trainingAccount) {
        var delegate = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
        var customize = OAuth2AuthorizationRequestCustomizers.withPkce();
        if (language != null) {
            // La préférence explicite prime aussi sur la langue d'une ancienne session du fournisseur.
            customize = customize.andThen(request -> request.additionalParameters(params -> {
                params.put("ui_locales", language);
                params.put("kc_locale", language);
            }));
        }
        if (trainingAccount != null) {
            // Une session de formation déjà ouverte doit pouvoir choisir un autre compte.
            // L'indice est propre à cette requête ; aucun état de connexion n'est partagé entre présentateurs.
            customize = customize.andThen(request -> request.additionalParameters(params -> {
                params.put("login_hint", trainingAccount);
                params.put("prompt", "login");
            }));
        }
        delegate.setAuthorizationRequestCustomizer(customize);
        return delegate;
    }

    private OAuth2AuthorizationRequestResolver select(HttpServletRequest request) {
        String language = request.getParameter("ui_locales");
        String hint = request.getParameter("login_hint");
        if (trainingSignIn && "login".equals(request.getParameter("prompt"))
                && hint != null && TRAINING_ACCOUNTS.contains(hint)) {
            log.debug("Ouverture du formulaire du compte de formation sélectionné");
            return create("fr".equals(language) || "en".equals(language) ? language : null, hint);
        }
        if ("fr".equals(language)) return french;
        if ("en".equals(language)) return english;
        if (language != null) log.debug("Langue de connexion ignorée [motif=langue-non-prise-en-charge]");
        // Un ancien favori sans préférence garde la négociation native du fournisseur d'identité.
        return standard;
    }

    @Override public @Nullable OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return select(request).resolve(request);
    }

    @Override public @Nullable OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registration) {
        return select(request).resolve(request, registration);
    }
}
