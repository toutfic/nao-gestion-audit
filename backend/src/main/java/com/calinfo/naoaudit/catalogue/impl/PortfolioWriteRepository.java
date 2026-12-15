package com.calinfo.naoaudit.catalogue.impl;

import com.calinfo.naoaudit.catalogue.PortfolioEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

/** Le verrou demandé par CatalogueService.lockPortfolio() couvre aussi les dépôts simultanés
 * pour lesquels aucune ligne de mission n'existe encore. */
interface PortfolioWriteRepository extends Repository<PortfolioEntity, String> {
    /** Le verrou est commun aux mises à jour administratives et à la création d'une mission. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PortfolioEntity> findById(String id);

    <S extends PortfolioEntity> S saveAndFlush(S row);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PortfolioEntity> findByIdAndApprovedTrue(String id);
}
