package com.calinfo.naoaudit.assignment.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.catalogue.PortfolioEntity;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.support.LogCapture;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Les traces doivent expliquer le périmètre et les décisions avec les seules données déjà disponibles. */
class AssignmentReadDecisionTest {
    @Test
    void registerShowsItsScopeAndFilteredCountWithoutReadingExtraData() {
        var page = PageRequest.of(1, 3);
        var organisation = new PortfolioEntity();
        organisation.setId("organisation-confidentielle");
        var row = spy(new AssignmentEntity());
        row.setPortfolio(organisation);
        row.setId("mission-confidentielle");
        var actor = new AuditActor("personne-confidentielle", "Nom privé", Set.of("AUDITEE", "ADMIN"),
                "division-confidentielle", organisation.getId());
        String text = "saisie-confidentielle", status = "statut-confidentiel";

        for (Level level : List.of(Level.DEBUG, Level.INFO)) {
            var missions = mock(AssignmentReadRepository.class);
            var service = new AssignmentQueryService(missions, mock(RequestReadRepository.class),
                    mock(DocumentReadRepository.class), mock(AssignmentEventReadRepository.class), (offset, size) -> page);
            when(missions.findByPortfolioAndStatusAndRegisterText(organisation.getId(), status, text, page))
                    .thenReturn(new PageImpl<>(List.of(row), page, 4));

            try (var logs = new LogCapture(AssignmentQueryService.class, level)) {
                var actual = service.list(actor, 3, 3, text, status);
                assertThat(actual.getData()).extracting(AssignmentResource::getId).containsExactly(row.getId());
                assertThat(actual.getCount()).isEqualTo(4);
                // L'organisme absent l'emporte sur le rôle ADMIN : aucune seconde recherche sur le registre complet.
                var noOrganisation = new AuditActor(actor.username(), actor.displayName(), actor.roles(), actor.division(), null);
                assertThat(service.list(noOrganisation, 3, 3, "", "").getData()).isEmpty();
                assertThatThrownBy(() -> service.visible(noOrganisation, row.getId())).isInstanceOf(AssignmentException.class);
                assertThatThrownBy(() -> service.list(actor, 3, 201, text, status)).isInstanceOf(AssignmentException.class);
                verify(missions).findByPortfolioAndStatusAndRegisterText(organisation.getId(), status, text, page);
                verifyNoMoreInteractions(missions);
                verify(row, never()).getAuditors();
                if (level == Level.DEBUG) {
                    assertThat(messages(logs)).contains("périmètre=ORGANISATION,", "périmètre=ORGANISATION_ABSENTE",
                            "rechercheActive=true", "statutActif=true", "début=3", "lot=1", "totalAutorisé=4",
                            "lot=0", "missionDansPérimètre=false", "limite=201")
                            .doesNotContain(text, status, row.getId(), actor.username(), actor.division(), organisation.getId());
                } else {
                    assertThat(logs.list).isEmpty();
                }
            }
        }
    }

    /** Le comité ne peut approuver sa propre soumission ; le journal donne la raison sans nommer le réviseur. */
    @Test
    void planDecisionDistinguishesTheSubmitterFromAnIndependentReviewer() {
        var reviewer = new AuditActor("personne-confidentielle", "Nom privé", Set.of("COMMITTEE"), null, null);
        var mission = new AssignmentResource();
        mission.setStatus("AWAITING_APPROVAL");
        try (var logs = new LogCapture(AssignmentPolicy.class)) {
            assertThat(AssignmentPolicy.actions(reviewer, mission, reviewer.username())).isEmpty();
            assertThat(AssignmentPolicy.actions(reviewer, mission, "autre-personne"))
                    .containsExactly("APPROVE_PLAN", "RETURN_PLAN");
            mission.setStatus("statut-confidentiel");
            assertThat(AssignmentPolicy.actions(reviewer, mission, "autre-personne")).isEmpty();
            assertThat(messages(logs)).contains("réviseurIndépendant=false", "réviseurIndépendant=true",
                    "actionsPermises=[APPROVE_PLAN, RETURN_PLAN]", "état=NON_RECONNU")
                    .doesNotContain(reviewer.username(), reviewer.displayName(), "autre-personne", mission.getStatus());
        }
    }

    private static String messages(LogCapture logs) {
        return logs.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.joining("\n"));
    }
}
