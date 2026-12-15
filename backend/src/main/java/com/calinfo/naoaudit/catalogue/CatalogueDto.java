package com.calinfo.naoaudit.catalogue;

import com.calinfo.naoaudit.common.Dto;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;

/**
 * Instantané renvoyé par CatalogueService.read() au service Angular du même nom.
 * WorkspaceView.init() partage cette réponse entre CatalogueView, AssignmentList et OperationForm.
 * Le couple id/rôle distingue les fonctions d'un agent ; OperationForm.people() ne propose à la
 * saisie que celles de la division de la mission. Le serveur les revérifie à l'écriture.
 */
@Getter @Setter @AllArgsConstructor
public class CatalogueDto implements Dto {
    private List<OrganisationDto> organisations;
    private List<PersonDto> people;
    private boolean canReceive;
    /** Indice d'affichage du formulaire Angular ; OrganisationService contrôle lui-même chaque requête. */
    private boolean canManageOrganisations;
    /** Tous les chefs sélectionnables par le gestionnaire, indépendants de son éventuelle division opérationnelle. */
    private List<PersonDto> managementHeads;

    /** L'affectation à la division et à son chef découle de cette entrée du portefeuille. */
    @Getter @Setter @AllArgsConstructor
    public static class OrganisationDto implements Dto {
        private String id, name, division, divisionHead;
        private boolean ministry;
        private boolean referenceRequired;
    }

    /** L'identifiant de l'agent désigne le profil applicatif synchronisé avec Keycloak. */
    @Getter @Setter @AllArgsConstructor
    public static class PersonDto implements Dto {
        private String id, name, role, division;
    }
}
