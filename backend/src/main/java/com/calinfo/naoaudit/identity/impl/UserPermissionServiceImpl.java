package com.calinfo.naoaudit.identity.impl;

import com.calinfo.naoaudit.identity.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Seule cette frontière écrit les habilitations locales. IdentityServiceImpl vérifie à chaque requête
 * que le sujet et son inscription SSO correspondent encore à ceux de l'attribution. */
@Slf4j
@Service
class UserPermissionServiceImpl implements UserPermissionService {
    private static final Set<String> BUSINESS = Set.of("REGISTRY", "COMMITTEE", "DIVISION_HEAD", "TEAM_LEADER", "AUDITOR", "AUDITEE");
    private static final Set<String> STAFF = Set.of("DIVISION_HEAD", "TEAM_LEADER", "AUDITOR");
    private final CurrentActorService identities;
    private final IdentityProfileWriteRepository profiles;
    private final AccessChangeWriteRepository history;
    private final ApprovedOrganisationDirectory organisations;
    private final IdentityProfileConverter converter = new IdentityProfileConverter();

    UserPermissionServiceImpl(CurrentActorService identities, IdentityProfileWriteRepository profiles,
                              AccessChangeWriteRepository history, ApprovedOrganisationDirectory organisations) {
        this.identities = identities;
        this.profiles = profiles;
        this.history = history;
        this.organisations = organisations;
    }

    @Override
    @Transactional
    public UserAccessDto update(String username, UserPermissionDto request) {
        var actor = identities.current();
        if (actor.isAuditee() || !actor.roles().contains("ADMIN") || actor.username().equals(username)) {
            log.debug("Attribution refusée [motif=administrateur-interne-distinct-requis]");
            throw new AccessDeniedException("identity.admin.required");
        }
        var target = profiles.findByUsername(username).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (target.getSubjectId() == null || target.getSourceRoles() == null || target.getSourceRoles().isBlank()
                || target.getRoles().contains("ADMIN") || Arrays.asList(target.getSourceRoles().split(",")).contains("ADMIN")) {
            log.debug("Attribution refusée [motif=compte-protégé-ou-identité-non-confirmée]");
            throw new AccessDeniedException("identity.admin.protected");
        }
        var roles = request.getRoles();
        if (roles == null || roles.isEmpty() || roles.stream().anyMatch(r -> r == null || !BUSINESS.contains(r))) {
            throw invalid();
        }
        boolean external = roles.contains("AUDITEE");
        String division = value(request.getDivision());
        String organisation = value(request.getOrganisation());
        if (external) {
            if (roles.size() != 1 || division != null || organisation == null || !organisations.existsByIdAndApprovedTrue(organisation)) throw invalid();
        } else if (organisation != null || (!Collections.disjoint(roles, STAFF)) != (division != null)) {
            throw invalid();
        }
        // Une identité explicitement classée externe dans le realm ne peut pas être promue en interne
        // ni être déplacée vers un autre organisme par l'application.
        if (Arrays.asList(target.getSourceRoles().split(",")).contains("AUDITEE")
                && (!external || !Objects.equals(target.getSourceOrganisation(), organisation))) throw invalid();
        String stored = String.join(",", new TreeSet<>(roles));
        boolean identical = target.isManagedAccess() && stored.equals(target.getStoredRoles())
                && Objects.equals(division, target.getDivision()) && Objects.equals(organisation, target.getOrganisation());
        if (identical) return converter.toDto(target);
        if (!Objects.equals(request.getRevision(), target.getGrantRevision())) {
            log.debug("Attribution refusée [motif=révision-dépassée]");
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        target.setManagedAccess(true);
        target.setStoredRoles(stored);
        target.setDivision(division);
        target.setOrganisation(organisation);
        target.setGrantRevision(target.getGrantRevision() + 1);
        history.save(new AccessChangeEntity(actor.username(), target));
        log.debug("Habilitation applicative enregistrée [externe={}, nombreDeRôles={}]", external, roles.size());
        return converter.toDto(target);
    }

    private static String value(String input) {
        if (input == null || input.isBlank()) return null;
        if (input.length() > 255 || input.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        return input.strip();
    }

    private static IdentityValidationException invalid() {
        log.debug("Attribution refusée [motif=périmètre-ou-rôles-incompatibles]");
        return new IdentityValidationException("identity.permission.invalid");
    }
}
