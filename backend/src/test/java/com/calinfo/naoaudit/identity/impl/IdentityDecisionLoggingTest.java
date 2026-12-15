package com.calinfo.naoaudit.identity.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.calinfo.naoaudit.common.PaginationFactory;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import com.calinfo.naoaudit.identity.IdentityProfileEntity;
import com.calinfo.naoaudit.identity.IdentityProfileReadRepository;
import com.calinfo.naoaudit.support.LogCapture;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.transaction.PlatformTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Le niveau du diagnostic ne doit influer ni sur l'autorisation ni sur les attributs relus. */
class IdentityDecisionLoggingTest {
    private static final String USERNAME = "identifiant-fictif";
    private static final String SUBJECT = "sujet-fictif";
    private static final String DIVISION = "division-fictive";
    private static final String ORGANISATION = "organisme-fictif";
    private static final String TOKEN = "jeton-fictif";
    private static final String UNKNOWN_ROLE = "habilitation-fictive";

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void authorisationExplainsTheFirstDifferenceWithoutAdditionalProfileReads(boolean diagnostic) {
        var profiles = mock(IdentityProfileReadRepository.class);
        var service = new IdentityServiceImpl(mock(PaginationFactory.class), profiles,
                mock(IdentityProfileWriteRepository.class), mock(AccessChangeWriteRepository.class),
                mock(PlatformTransactionManager.class), new ExceptionReportRegistry());
        var profile = spy(new IdentityProfileEntity());
        profile.setEnabled(true);
        profile.setSubjectId(SUBJECT);
        profile.setStoredRoles("AUDITOR");
        profile.setDivision(DIVISION);
        profile.setOrganisation(ORGANISATION);
        when(profiles.findById(USERNAME)).thenReturn(Optional.of(profile));
        var actor = user("AUDITOR");

        try (var events = new LogCapture(IdentityServiceImpl.class, diagnostic ? Level.DEBUG : Level.INFO)) {
            assertThat(service.allowed(user(UNKNOWN_ROLE))).isFalse();
            verifyNoInteractions(profiles);
            assertThat(service.allowed(actor)).isTrue();
            profile.setEnabled(false);
            assertThat(service.allowed(actor)).isFalse();
            // Le refus pour suspension précède la lecture du sujet, des rôles et du périmètre.
            verify(profiles, times(2)).findById(USERNAME);
            verify(profile).getSubjectId();
            verify(profile).getRoles();
            verify(profile).getDivision();
            verify(profile).getOrganisation();

            if (diagnostic) {
                var messages = events.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
                assertThat(messages).anyMatch(m -> m.contains("motif=aucun-rôle-reconnu"))
                        .anyMatch(m -> m.contains("motif=profil-actif-et-concordant"))
                        .anyMatch(m -> m.contains("motif=profil-suspendu"));
                assertThat(String.join("\n", messages)).doesNotContain(USERNAME, SUBJECT, DIVISION, ORGANISATION,
                        TOKEN, UNKNOWN_ROLE);
                assertThat(events.list).allMatch(event -> event.getLevel() == Level.DEBUG && event.getThrowableProxy() == null);
            } else {
                assertThat(events.list).isEmpty();
            }
        }
    }

    private static OidcUser user(String role) {
        var token = OidcIdToken.withTokenValue(TOKEN).subject(SUBJECT)
                .claim("preferred_username", USERNAME).claim("roles", List.of(role))
                .claim("division", DIVISION).claim("organisation", ORGANISATION).build();
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token);
    }
}
