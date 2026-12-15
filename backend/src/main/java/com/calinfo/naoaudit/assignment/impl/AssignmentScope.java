package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.identity.AuditActor;

/** Les services déterminent le périmètre depuis l'identité authentifiée avant de choisir leur lecture
 * ou leur verrou. Le rôle externe prime sur tout cumul de rôles internes. */
record AssignmentScope(String username, String organisation, String division, boolean external,
                       boolean unrestricted, boolean head, boolean lead, boolean auditor) {
    /** Variante commune aux recherches de liste et de détail. Seule cette catégorie est journalisable. */
    enum Visibility { ORGANISATION_ABSENTE, ORGANISATION, REGISTRE, AFFECTATIONS }

    Visibility visibility() {
        // Une session portant AUDITEE sans organisme n'obtient pas un périmètre interne en repli.
        if (external) return organisation == null ? Visibility.ORGANISATION_ABSENTE : Visibility.ORGANISATION;
        return unrestricted ? Visibility.REGISTRE : Visibility.AFFECTATIONS;
    }

    static AssignmentScope of(AuditActor actor) {
        var roles = actor.roles();
        return new AssignmentScope(actor.username(), actor.organisation(), actor.division(), actor.isAuditee(),
                actor.hasOfficeWideRole(), roles.contains("DIVISION_HEAD"),
                roles.contains("TEAM_LEADER"), roles.contains("AUDITOR"));
    }
}
