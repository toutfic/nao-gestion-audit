package com.calinfo.naoaudit.config;

import com.calinfo.naoaudit.identity.IdentityService;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/**
 * Le navigateur reçoit une session applicative. Spring échange le code avec Keycloak côté serveur.
 * Les identifiants restent dans le formulaire du fournisseur. Son origine publique peut être distincte de l'application.
 */
@Slf4j
@Configuration
class SecurityConfig {
    @Bean
    ClientRegistrationRepository clients(@Value("${NAO_PUBLIC_ORIGIN}") String origin,
            @Value("${NAO_OIDC_ISSUER}") String issuer, @Value("${NAO_OIDC_INTERNAL}") String internal,
            @Value("${NAO_OIDC_SECRET}") String secret) {
        // L'issuer signé est public, mais les échanges serveur et les clés passent par le réseau privé Docker.
        var registration = ClientRegistration.withRegistrationId("nao")
                .clientId("nao-app").clientName("Audit workspace").clientSecret(secret)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .redirectUri(origin + "/login/oauth2/code/nao").scope("openid", "profile")
                .issuerUri(issuer).authorizationUri(issuer + "/protocol/openid-connect/auth")
                .tokenUri(internal + "/protocol/openid-connect/token")
                .jwkSetUri(internal + "/protocol/openid-connect/certs")
                .providerConfigurationMetadata(Map.of("end_session_endpoint", issuer + "/protocol/openid-connect/logout"))
                .userNameAttributeName("sub").build();
        return new InMemoryClientRegistrationRepository(registration);
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, ClientRegistrationRepository clients, IdentityService identity,
            AuthenticationEntryPoint authenticationRequired, AccessDeniedHandler accessDenied,
            @Value("${NAO_PUBLIC_ORIGIN}") String origin, @Value("${NAO_COOKIE_SECURE:true}") boolean secure,
            @Value("${NAO_TRAINING_SIGN_IN:false}") boolean trainingSignIn)
            throws Exception {
        var requests = new WorkspaceAuthorizationRequestResolver(clients, trainingSignIn);
        var users = new OidcUserService();
        var logout = new OidcClientInitiatedLogoutSuccessHandler(clients);
        logout.setPostLogoutRedirectUri(origin + "/");
        var browserRedirect = new DefaultRedirectStrategy();
        logout.setRedirectStrategy((request, response, target) -> {
            // SessionService.logout() valide le POST sous protection CSRF puis navigue dans l'onglet.
            // Une redirection suivie par HttpClient se heurterait à la politique de même origine.
            if ("text/uri-list".equals(request.getHeader(HttpHeaders.ACCEPT))) {
                log.debug("Déconnexion de l'interface : transmission de la destination calculée par Spring");
                // L'URL peut contenir l'indice de session OIDC ; elle ne doit être ni journalisée ni mise en cache.
                response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                response.setContentType("text/uri-list");
                response.getWriter().write(target);
                return;
            }
            log.debug("Déconnexion par navigation : redirection HTTP standard");
            browserRedirect.sendRedirect(request, response, target);
        });
        var csrfCookie = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfCookie.setCookieCustomizer(cookie -> cookie.path("/").sameSite("Lax").secure(secure));
        http.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfCookie))
                .requestCache(cache -> cache.disable())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(authenticationRequired).accessDeniedHandler(accessDenied))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/**").access((authentication, context) -> {
                            if (authentication.get().getPrincipal() instanceof OidcUser user) {
                                // Le contrôle du profil et la trace de sa décision appartiennent au service d'identité.
                                return new AuthorizationDecision(identity.allowed(user));
                            }
                            log.debug("Accès API refusé avant consultation du profil [motif=identité OIDC absente]");
                            return new AuthorizationDecision(false);
                        })
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/*.js", "/*.css", "/*.ico", "/*.svg",
                                "/assets/**", "/media/**", "/oauth2/authorization/nao", "/login/oauth2/code/nao").permitAll()
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .anyRequest().denyAll())
                .oauth2Login(login -> login.loginPage("/")
                        .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(requests))
                        .userInfoEndpoint(endpoint -> endpoint.oidcUserService(request -> {
                            var user = users.loadUser(request);
                            identity.synchronise(user);
                            return user;
                        }))
                        .defaultSuccessUrl(origin + "/", true).failureUrl(origin + "/?login=failed"))
                .logout(config -> config.logoutSuccessHandler(logout))
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                        + "img-src 'self' data:; font-src 'self'; connect-src 'self'; "
                        + "frame-ancestors 'none'; form-action 'self'; base-uri 'self'; object-src 'none'")));
        return http.build();
    }
}
