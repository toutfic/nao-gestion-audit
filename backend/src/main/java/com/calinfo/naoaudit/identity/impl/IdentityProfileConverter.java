package com.calinfo.naoaudit.identity.impl;

import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.IdentityProfileEntity;
import com.calinfo.naoaudit.identity.UserAccessDto;
import java.util.TreeSet;
import java.util.Objects;
import java.util.Set;

/** Transpose les attributs publics entre identité validée, stockage historique et représentation Angular. */
class IdentityProfileConverter {
    UserAccessDto toDto(IdentityProfileEntity profile) {
        return new UserAccessDto(profile.getUsername(), profile.getDisplayName(), profile.getRoles(),
                profile.getDivision(), profile.getOrganisation(), profile.isEnabled(),
                profile.getSubjectId() != null && profile.getSourceRoles() != null && !profile.getSourceRoles().isBlank()
                    && !profile.getRoles().contains("ADMIN"), profile.getGrantRevision());
    }

    UserAccessDto toSessionDto(AuditActor actor) {
        return new UserAccessDto(actor.username(), actor.displayName(), actor.roles(),
                actor.division(), actor.organisation(), true, false, 0);
    }

    /** WORKSPACE_MEMBER permet l'inscription SSO. Il ne confère aucune action métier. */
    static Set<String> businessRoles(Set<String> signed) {
        if (!signed.contains("WORKSPACE_MEMBER")) return signed;
        var result = new TreeSet<>(signed);
        result.remove("WORKSPACE_MEMBER");
        return result;
    }

    /** La comparaison porte également sur les deux périmètres ; un ancien jeton ne peut reprendre des droits déplacés. */
    boolean sameSource(AuditActor signed, IdentityProfileEntity profile) {
        return String.join(",", new TreeSet<>(signed.roles())).equals(profile.getSourceRoles())
                && Objects.equals(signed.division(), profile.getSourceDivision())
                && Objects.equals(signed.organisation(), profile.getSourceOrganisation());
    }

    /** Une reconnexion identique préserve une attribution locale. Un déplacement dans l'annuaire
     * invalide cette décision et reprend les seules habilitations signées par l'institution. */
    void copyClaims(String subject, AuditActor actor, IdentityProfileEntity profile) {
        profile.setSubjectId(subject);
        profile.setDisplayName(actor.displayName());
        boolean changed = !sameSource(actor, profile);
        if (profile.isManagedAccess() && !changed) return;
        if (changed) {
            profile.setGrantRevision(profile.getGrantRevision() + 1);
            profile.setManagedAccess(false);
            profile.setSourceRoles(String.join(",", new TreeSet<>(actor.roles())));
            profile.setSourceDivision(actor.division());
            profile.setSourceOrganisation(actor.organisation());
        }
        profile.setStoredRoles(String.join(",", new TreeSet<>(businessRoles(actor.roles()))));
        profile.setDivision(actor.division());
        profile.setOrganisation(actor.organisation());
    }
}
