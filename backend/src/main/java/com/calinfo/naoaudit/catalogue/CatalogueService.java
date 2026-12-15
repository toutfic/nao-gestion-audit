package com.calinfo.naoaudit.catalogue;

import com.calinfo.naoaudit.identity.AuditActor;
import java.util.List;
import java.util.Optional;

/** Contrat du portefeuille approuvé et des fonctions visibles. Les missions le consultent sans gérer l'annuaire. */
public interface CatalogueService {
    /** Produit l'instantané de la session demandé par CatalogueController.read(). */
    CatalogueDto read();

    /**
     * Fonctions visibles pour l'acteur déjà authentifié par le service appelant. AssignmentServiceImpl.assignTeam()
     * les relit dans sa transaction et vérifie la division et le rôle requis pour chaque position.
     * Un agent qualifié à plusieurs titres figure une fois par rôle, comme dans CatalogueDto.people.
     */
    List<CatalogueDto.PersonDto> eligiblePeople(AuditActor actor);

    /**
     * Réserve exclusivement un rattachement actuellement approuvé lorsque l'appelant doit
     * l'utiliser dans sa propre transaction. La réception emploie lockPortfolio pour reconnaître les rejeux.
     */
    Optional<PortfolioEntity> lockApprovedPortfolio(String organisationId);

    /** Réserve également une entrée inactive pour reconnaître le rejeu d'un dépôt antérieur à son retrait.
     * AssignmentServiceImpl.create contrôle ensuite l'approbation avant toute nouvelle mission. */
    Optional<PortfolioEntity> lockPortfolio(String organisationId);
}
