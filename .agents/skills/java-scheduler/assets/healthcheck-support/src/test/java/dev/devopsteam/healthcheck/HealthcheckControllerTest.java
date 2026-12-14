package dev.devopsteam.healthcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Vérifie que connaître un UUID ne suffit pas à déclencher un traitement métier. */
class HealthcheckControllerTest {

    private static final String UUID = "50f54006-758b-4b69-bf0b-098b112364d2";
    private final HealthcheckService registry = mock(HealthcheckService.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private MockMvc mvc;

    @BeforeEach
    void prepareController() {
        mvc = MockMvcBuilders.standaloneSetup(new HealthcheckController(
                registry, publisher, new HealthcheckProperties())).build();
    }

    @Test
    void refuseLeVisiteurAnonyme() throws Exception {
        mvc.perform(get("/healthchecks/{uuid}/launch", UUID)).andExpect(status().isUnauthorized());
        verifyNoInteractions(publisher);
    }

    @Test
    void refuseLeCompteSansRoleExploitation() throws Exception {
        mvc.perform(get("/healthchecks/{uuid}/launch", UUID).principal(() -> "lecteur"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(publisher);
    }

    @Test
    void retourne404PourUnUuidInconnuSansPublierDEvenement() throws Exception {
        when(registry.getNameFromUuid(UUID)).thenReturn(Optional.empty());
        mvc.perform(authorizedRequest()).andExpect(status().isNotFound());
        verifyNoInteractions(publisher);
    }

    @Test
    void publieLeNomDuJobPourUneRelanceAutorisee() throws Exception {
        when(registry.getNameFromUuid(UUID)).thenReturn(Optional.of("COMMANDES_EXPORT"));
        when(registry.getAllInitialName()).thenReturn(List.of("COMMANDES_EXPORT"));
        mvc.perform(authorizedRequest()).andExpect(status().isNoContent());

        ArgumentCaptor<HealthcheckEvent> event = ArgumentCaptor.forClass(HealthcheckEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertThat(event.getValue().getEventName()).isEqualTo("COMMANDES_EXPORT");
    }

    @Test
    void refuseUneAncienneIdentiteDontLeJobEstDesactive() throws Exception {
        when(registry.getNameFromUuid(UUID)).thenReturn(Optional.of("COMMANDES_EXPORT"));
        when(registry.getAllInitialName()).thenReturn(List.of());

        mvc.perform(authorizedRequest()).andExpect(status().isNotFound());
        verifyNoInteractions(publisher);
    }

    private MockHttpServletRequestBuilder authorizedRequest() {
        return get("/healthchecks/{uuid}/launch", UUID)
                .principal(() -> "operateur")
                .with(request -> {
                    request.addUserRole("SCHEDULER_ADMIN");
                    return request;
                });
    }
}
