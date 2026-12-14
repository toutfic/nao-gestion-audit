package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/** Vérifie le protocole distant sans réseau et sans exposer de configuration réelle. */
class RestHealthcheckClientTest {

    private static final String UUID = "50f54006-758b-4b69-bf0b-098b112364d2";
    private static final String BASE = "https://monitor.invalid";
    private static final String LAUNCH_URL = "https://application.invalid/healthchecks/" + UUID + "/launch";
    private MockRestServiceServer server;
    private RestHealthcheckClient client;

    @BeforeEach
    void prepareTransportSimule() {
        HealthcheckProperties properties = new HealthcheckProperties();
        properties.setEnabled(true);
        properties.setBaseUrl(URI.create(BASE));
        properties.setPublicBaseUrl(URI.create("https://application.invalid"));
        properties.setApiKey("cle-factice-du-test");
        RestTemplate transport = new RestTemplate();
        server = MockRestServiceServer.bindTo(transport).build();
        client = new RestHealthcheckClient(properties, transport);
    }

    @Test
    void litLeCatalogueEtCreeUnCheckAvecLesChampsDeGestion() {
        server.expect(requestTo(BASE + "/api/v1/checks/"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Api-Key", "cle-factice-du-test"))
                .andRespond(withSuccess("{\"checks\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/api/v1/checks/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Api-Key", "cle-factice-du-test"))
                .andExpect(content().json("{\"name\":\"COMMANDES_EXPORT\",\"desc\":\"\"}"))
                .andRespond(withSuccess("{\"name\":\"COMMANDES_EXPORT\",\"desc\":\"\",\"ping_url\":\""
                        + BASE + "/ping/" + UUID + "\"}", MediaType.APPLICATION_JSON));

        assertThat(client.listChecks()).isEmpty();
        RemoteHealthcheck created = client.createCheck("COMMANDES_EXPORT");
        assertThat(created.name()).isEqualTo("COMMANDES_EXPORT");
        assertThat(created.uuid()).isEqualTo(UUID);
        server.verify();
    }

    @Test
    void conserveLesNotesEtRemplaceLeLienGereSansLeDupliquer() {
        String previousDescription = "Note conservée par l'exploitation\n"
                + "Relance du scheduler (GET authentifié) : " + LAUNCH_URL;
        RemoteHealthcheck remote = new RemoteHealthcheck(
                "COMMANDES_EXPORT", previousDescription, BASE + "/ping/" + UUID);
        server.expect(requestTo(BASE + "/api/v1/checks/" + UUID))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> {
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    String description = new ObjectMapper().readTree(body).get("desc").asText();
                    assertThat(description).contains("Note conservée par l'exploitation", LAUNCH_URL);
                    assertThat(StringUtils.countOccurrencesOf(description, LAUNCH_URL)).isEqualTo(1);
                })
                .andRespond(withSuccess());

        client.updateLaunchUrl(remote, LAUNCH_URL);
        server.verify();
    }

    @Test
    void distingueLesTroisPhasesSansTransmettreLaCleDeGestionAuxPings() {
        for (String suffix : new String[] {"/start", "", "/fail"}) {
            server.expect(requestTo(BASE + "/ping/" + UUID + suffix))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(headerDoesNotExist("X-Api-Key"))
                    .andRespond(withSuccess());
        }

        client.ping(UUID, PingPhase.START);
        client.ping(UUID, PingPhase.SUCCESS);
        client.ping(UUID, PingPhase.FAILURE);
        server.verify();
    }

    @Test
    void nePropagePasLesInformationsSensiblesDuneErreurHttp() {
        server.expect(requestTo(BASE + "/api/v1/checks/"))
                .andRespond(withServerError().body("corps-sensible-factice"));

        assertThatThrownBy(client::listChecks)
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(RuntimeException.class)
                .hasMessageNotContaining(BASE)
                .hasMessageNotContaining("corps-sensible-factice")
                .hasMessageNotContaining("cle-factice-du-test")
                .satisfies(failure -> {
                    // Même un logger DEBUG imprimant toute la chaîne ne doit retrouver le corps HTTP.
                    StringWriter diagnostic = new StringWriter();
                    failure.printStackTrace(new PrintWriter(diagnostic));
                    assertThat(diagnostic.toString()).contains("Type d'origine :")
                            .doesNotContain(BASE, "corps-sensible-factice", "cle-factice-du-test");
                });
        server.verify();
    }
}
