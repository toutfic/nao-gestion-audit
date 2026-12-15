package com.calinfo.naoaudit.identity;

import java.util.Set;

/** Identité métier issue du jeton vérifié ; les paramètres des formulaires ne peuvent modifier sa portée. */
public record AuditActor(String username, String displayName, Set<String> roles, String division, String organisation) {
    public AuditActor {
        roles = Set.copyOf(roles);
    }

    /** Le rôle de l'organisme prévaut même si la session détient aussi un rôle interne. */
    public boolean isAuditee() {
        return roles.contains("AUDITEE");
    }

    /** Portée interne utilisée par le registre des missions et le portefeuille du catalogue, après le contrôle externe. */
    public boolean hasOfficeWideRole() {
        return roles.contains("REGISTRY") || roles.contains("COMMITTEE") || roles.contains("ADMIN");
    }

    /**
     * CatalogueService.read() annonce cette capacité au formulaire. AssignmentServiceImpl.create()
     * la contrôle de nouveau, puis vérifie l'organisme effectivement demandé et son approbation.
     */
    public boolean canReceiveStatements() {
        return isAuditee() ? organisation != null && !organisation.isBlank() : roles.contains("REGISTRY");
    }

    /** Utilisé à la fois pour la capacité annoncée par CatalogueService et chaque route d'OrganisationService. */
    public boolean canManageOrganisations() {
        return !isAuditee() && roles.contains("ADMIN");
    }
}
