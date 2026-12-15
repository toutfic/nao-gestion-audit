package com.calinfo.naoaudit.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Arrays;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

/**
 * Compte local rattaché au sujet du realm. L'identifiant de connexion et les rôles sont lus par
 * le service de mission pour constituer des équipes. Un profil préchargé peut n'avoir aucun sujet
 * jusqu'à sa première connexion. Les modifications sont orchestrées par le service d'identité.
 */
@Getter
@Entity
@Table(name = "identity_profile")
public class IdentityProfileEntity {
    @Id
    private String username;

    @Setter
    @Column(name = "subject_id", unique = true)
    private String subjectId;

    @Setter
    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Setter
    @Column(name = "roles", nullable = false, length = 200)
    private String storedRoles;

    @Setter
    private String division;

    @Setter
    private String organisation;

    @Setter
    @Column(nullable = false)
    private boolean enabled;

    @Setter private boolean managedAccess;
    @Setter private long grantRevision;
    @Setter private String sourceRoles;
    @Setter private String sourceDivision;
    @Setter private String sourceOrganisation;

    /** Le stockage CSV trié est historique ; les consommateurs travaillent sur un ensemble immuable. */
    public Set<String> getRoles() {
        return storedRoles.isEmpty() ? Set.of() : Set.copyOf(Arrays.asList(storedRoles.split(",")));
    }

    /**
     * Fonctions utilisables pour une affectation interne. CatalogueService.eligiblePeople et
     * OrganisationService.update appliquent au candidat la même priorité AUDITEE qu'AuditActor à sa session.
     */
    public Set<String> eligibleInternalRoles() {
        var roles = getRoles();
        // Un cumul issu de l'annuaire SSO ne pourra jamais agir comme personnel NAO dans cette application.
        return !enabled || roles.contains("AUDITEE") ? Set.of() : roles;
    }
}
