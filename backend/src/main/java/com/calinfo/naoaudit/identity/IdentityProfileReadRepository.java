package com.calinfo.naoaudit.identity;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/**
 * Lectures des comptes et des profils actifs. CatalogueService.eligiblePeople() choisit la
 * portée de division puis conserve les fonctions éligibles, utilisées aussi au moment de l'affectation.
 */
public interface IdentityProfileReadRepository extends Repository<IdentityProfileEntity, String> {
    Optional<IdentityProfileEntity> findById(String username);

    /**
     * Le nom de connexion unique stabilise les pages de {@link IdentityService#list}.
     * Le service fournit un Pageable sans tri. Les comptes suspendus restent visibles pour permettre leur réactivation.
     */
    Page<IdentityProfileEntity> findAllByOrderByUsernameAsc(Pageable window);

    List<IdentityProfileEntity> findByEnabledTrueOrderByDisplayNameAscUsernameAsc();
    List<IdentityProfileEntity> findByEnabledTrueAndDivisionOrderByDisplayNameAscUsernameAsc(String division);
}
