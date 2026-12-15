package com.calinfo.naoaudit.identity;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Vérifie que la révocation en base prend effet même pour la session OIDC déjà ouverte. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:identity;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.liquibase.contexts=demo",
        "NAO_PUBLIC_ORIGIN=http://localhost:8080", "NAO_OIDC_ISSUER=http://localhost:8080/identity/realms/nao",
        "NAO_OIDC_INTERNAL=http://localhost:8081/identity/realms/nao", "NAO_OIDC_SECRET=test-only", "NAO_COOKIE_SECURE=false"
})
class IdentityAccessIntegrationTest {
    @Autowired WebApplicationContext context;
    @Autowired IdentityService identities;
    @Autowired IdentityProfileReadRepository profiles;
    @Autowired ClientRegistrationRepository clients;
    private MockMvc mvc;

    @BeforeEach
    void prepare() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        // Les comptes de démonstration suivent la même liaison de sujet que le callback OIDC réel.
        identities.synchronise(principal("admin", "admin", "ADMIN", "North"));
        identities.synchronise(principal("auditor", "auditor", "AUDITOR", "North"));
    }

    private static OidcUser principal(String username, String subject, String role, String division) {
        var token = OidcIdToken.withTokenValue("test-only")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .subject(subject).claim("preferred_username", username).claim("division", division)
                .claim("roles", List.of(role)).build();
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token);
    }

    private static RequestPostProcessor user(String username, String role) {
        return oidcLogin().oidcUser(principal(username, username, role, "North"));
    }

    @Test
    void apiRequiresSessionAndRecognisedRole() throws Exception {
        mvc.perform(get("/api/v1/users/current")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("identity.required")).andExpect(jsonPath("$.arguments").isEmpty());
        mvc.perform(get("/api/v1/users/current").with(user("auditor", "UNKNOWN"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("identity.forbidden")).andExpect(jsonPath("$.arguments").isEmpty());
        mvc.perform(get("/api/v1/users/current").with(user("auditor", "AUDITOR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("auditor"));
        mvc.perform(get("/api/v1/users").with(user("auditor", "AUDITOR"))).andExpect(status().isForbidden());
    }

    @Test
    void changesRequireCsrfAndApplyImmediately() throws Exception {
        var admin = user("admin", "ADMIN");
        var auditor = user("auditor", "AUDITOR");
        // Reproduit le contrat Angular : le jeton lu dans le cookie est renvoyé brut dans l'en-tête.
        var cookie = mvc.perform(get("/api/v1/users/current").with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(cookie);
        mvc.perform(put("/api/v1/users/auditor").with(admin)
                .contentType("application/json").content("{\"enabled\":false}")).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/users/auditor").with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue())
                .contentType("application/json").content("{\"enabled\":false}")).andExpect(status().isOk());
        identities.synchronise(principal("auditor", "auditor", "AUDITOR", "North"));
        mvc.perform(get("/api/v1/users/current").with(auditor)).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/users/auditor").with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue())
                .contentType("application/json").content("{\"enabled\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/current").with(auditor)).andExpect(status().isOk());
        mvc.perform(put("/api/v1/users/admin").with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue())
                .contentType("application/json").content("{\"enabled\":false}")).andExpect(status().isForbidden());
    }

    @Test
    void resynchronisedProfileRejectsTheOldDivision() throws Exception {
        var stale = user("auditor", "AUDITOR");
        identities.synchronise(principal("auditor", "auditor", "AUDITOR", "South"));
        try {
            mvc.perform(get("/api/v1/users/current").with(stale)).andExpect(status().isForbidden());
        } finally {
            identities.synchronise(principal("auditor", "auditor", "AUDITOR", "North"));
        }
    }

    /** Une première connexion crée le profil ; la réutilisation du nom par un autre sujet ne transfère aucun droit. */
    @Test
    void firstLoginBindsSubjectWithoutReassigningAnExistingProfile() {
        var original = principal("trial-member", "trial-subject", "AUDITOR", "North");
        var recreated = principal("trial-member", "another-subject", "ADMIN", "South");
        identities.synchronise(original);
        identities.synchronise(recreated);
        org.junit.jupiter.api.Assertions.assertTrue(identities.allowed(original));
        org.junit.jupiter.api.Assertions.assertFalse(identities.allowed(recreated));
    }

    /** Une collision sur le sujet d'un autre compte n'est pas une première connexion concurrente récupérable. */
    @Test
    void reusingSubjectWithAnotherUsernameRollsBackTheNewProfile() {
        var original = principal("registered-identity", "unique-subject", "AUDITOR", "North");
        var renamed = principal("different-identity", "unique-subject", "AUDITOR", "North");
        identities.synchronise(original);
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> identities.synchronise(renamed));
        org.junit.jupiter.api.Assertions.assertTrue(identities.allowed(original));
        org.junit.jupiter.api.Assertions.assertFalse(identities.allowed(renamed));
    }

    /** Deux callbacks OIDC concurrents disputant le même nom ne peuvent ni changer le sujet ni cumuler les droits. */
    @Test
    void concurrentFirstLoginsProduceExactlyOneBoundSubject() throws Exception {
        var first = principal("race-member", "race-one", "AUDITOR", "North");
        var second = principal("race-member", "race-two", "ADMIN", "South");
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var futures = List.of(first, second).stream().map(user -> workers.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new AssertionError("Concurrent login timed out");
                identities.synchronise(user);
                return null;
            })).toList();
            org.junit.jupiter.api.Assertions.assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (var result : futures) result.get(10, TimeUnit.SECONDS);
        }
        org.junit.jupiter.api.Assertions.assertNotEquals(identities.allowed(first), identities.allowed(second));
    }

    /** L'administrateur peut parcourir ou dépasser l'annuaire sans modifier l'ordre des comptes ni le total annoncé. */
    @Test
    void directoryUsesTheExactOffsetAndValidatesTheRange() throws Exception {
        var all = mvc.perform(get("/api/v1/users?start=0&limit=100").with(user("admin", "ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int accounts = JsonPath.read(all, "$.data.length()");
        // Un autre consommateur peut fournir la page Spring standard ; l'annuaire conserve
        // son ordre par identifiant et le même total que le contrat HTTP à décalage exact.
        var first = profiles.findAllByOrderByUsernameAsc(PageRequest.of(0, 2));
        org.junit.jupiter.api.Assertions.assertEquals(accounts, first.getTotalElements());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("admin", "auditee"), first.map(IdentityProfileEntity::getUsername).getContent());
        mvc.perform(get("/api/v1/users?start=1&limit=2").with(user("admin", "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].username").value("auditee"))
                .andExpect(jsonPath("$.data[1].username").value("auditor"))
                .andExpect(jsonPath("$.count").value(accounts));
        mvc.perform(get("/api/v1/users").param("start", String.valueOf(accounts)).param("limit", "2")
                        .with(user("admin", "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.count").value(accounts));
        mvc.perform(get("/api/v1/users?start=-1&limit=2").with(user("admin", "ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("identity.pagination.invalid"));
    }

    @Test
    void loginUsesCodeFlowWithPkce() throws Exception {
        mvc.perform(get("/oauth2/authorization/nao")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.startsWith("http://localhost:8080/identity/realms/nao/protocol/openid-connect/auth?"),
                        org.hamcrest.Matchers.containsString("code_challenge_method=S256"),
                        org.hamcrest.Matchers.containsString("response_type=code"))));
    }

    /** Une requête Angular doit obtenir la destination de déconnexion sans suivre de redirection XHR.
     * Le navigateur l'ouvre ensuite avec les cookies propres au fournisseur d'identité. */
    @Test
    void logoutReturnsProviderNavigationOnlyAfterCsrfValidation() throws Exception {
        var session = oidcLogin().clientRegistration(clients.findByRegistrationId("nao"))
                .oidcUser(principal("admin", "admin", "ADMIN", "North"));
        var cookie = mvc.perform(get("/api/v1/users/current").with(session))
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(cookie);
        mvc.perform(post("/logout").with(session).accept("text/uri-list"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/logout").with(session).accept("text/uri-list")
                        .cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentTypeCompatibleWith("text/uri-list"))
                .andExpect(content().string(org.hamcrest.Matchers.startsWith(
                        "http://localhost:8080/identity/realms/nao/protocol/openid-connect/logout?")));
    }

    /** Le sélecteur Angular transmet une seule des deux langues. La protection PKCE reste présente
     * sur les deux chemins ; une préférence inconnue laisse Keycloak choisir sa langue. */
    @Test
    void loginKeepsTheSupportedInterfaceLanguage() throws Exception {
        for (String language : List.of("en", "fr")) {
            mvc.perform(get("/oauth2/authorization/nao").param("ui_locales", language))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(header().string("Location", org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.containsString("ui_locales=" + language),
                            org.hamcrest.Matchers.containsString("kc_locale=" + language),
                            org.hamcrest.Matchers.containsString("code_challenge_method=S256"))));
        }
        mvc.perform(get("/oauth2/authorization/nao").param("ui_locales", "unknown"))
                .andExpect(header().string("Location", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ui_locales="))));
        // Une URL copiée de la formation ne présélectionne jamais un compte sur le site ordinaire.
        mvc.perform(get("/oauth2/authorization/nao").param("login_hint", "registry").param("prompt", "login"))
                .andExpect(header().string("Location", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("login_hint="))));
    }

    /** Part de la première connexion d'un membre SSO sans droits. L'habilitation métier est immédiatement
     * visible dans la même session et une nouvelle authentification identique conserve la décision locale. */
    @Test
    void administratorCanQualifyAnInstitutionalMemberWithoutGivingRealmAdministration() throws Exception {
        var person = principal("zz-new-member", "subject-commissioning", "WORKSPACE_MEMBER", "North");
        identities.synchronise(person);
        var member = oidcLogin().oidcUser(person);
        var admin = user("admin", "ADMIN");
        var path = "/api/v1/users/zz-new-member/permissions/current";
        // Employer le véritable cookie SPA ; le post-processeur csrf() remplace le repository partagé du filtre.
        var cookie = mvc.perform(get("/api/v1/users/current").with(admin)).andReturn().getResponse().getCookie("XSRF-TOKEN");
        org.junit.jupiter.api.Assertions.assertNotNull(cookie);
        long revision = profiles.findById("zz-new-member").orElseThrow().getGrantRevision();
        String payload = "{\"roles\":[\"TEAM_LEADER\"],\"division\":\"North\",\"revision\":" + revision + "}";
        mvc.perform(get("/api/v1/users/current").with(member)).andExpect(status().isForbidden());
        mvc.perform(put(path).contentType("application/json").content(payload).with(admin)).andExpect(status().isForbidden());
        mvc.perform(put(path).contentType("application/json").content(payload).with(user("auditor","AUDITOR")).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
                .andExpect(status().isForbidden());
        mvc.perform(put(path).contentType("application/json").content(payload).with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("TEAM_LEADER"));
        // Une reprise identique ne crée pas de seconde décision ; une saisie concurrente différente échoue.
        mvc.perform(put(path).contentType("application/json").content(payload).with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue())).andExpect(status().isOk());
        mvc.perform(put(path).contentType("application/json").content(payload.replace("North","South")).with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
                .andExpect(status().isConflict());
        mvc.perform(put(path).contentType("application/json").content(payload.replace("TEAM_LEADER","ADMIN")).with(admin).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue()))
                .andExpect(status().isBadRequest());
        identities.synchronise(person);
        mvc.perform(get("/api/v1/users/current").with(member)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("TEAM_LEADER")).andExpect(jsonPath("$.division").value("North"));
        // Le changement de périmètre dans le realm annule l'habilitation et l'ancien jeton perd la session.
        identities.synchronise(principal("zz-new-member", "subject-commissioning", "WORKSPACE_MEMBER", "South"));
        mvc.perform(get("/api/v1/users/current").with(member)).andExpect(status().isForbidden());
    }
}
