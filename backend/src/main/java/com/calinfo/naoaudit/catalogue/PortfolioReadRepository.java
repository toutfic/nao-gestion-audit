package com.calinfo.naoaudit.catalogue;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/** Le portefeuille actif borne la consultation du catalogue par division ou organisme.
 * Deux organismes peuvent porter le même nom ; leur identifiant stabilise alors leur ordre à l'écran. */
public interface PortfolioReadRepository extends Repository<PortfolioEntity, String>,
        com.calinfo.naoaudit.identity.ApprovedOrganisationDirectory {
    /** L'administration doit aussi retrouver les organismes retirés des nouvelles réceptions. */
    Page<PortfolioEntity> findAllByOrderByNameAscIdAsc(Pageable window);
    Optional<PortfolioEntity> findById(String id);
    List<PortfolioEntity> findByApprovedTrueOrderByNameAscIdAsc();
    List<PortfolioEntity> findByApprovedTrueAndId(String id);
    List<PortfolioEntity> findByApprovedTrueAndDivisionOrderByNameAscIdAsc(String division);
}
