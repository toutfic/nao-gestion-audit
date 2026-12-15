package com.calinfo.naoaudit.catalogue.impl;

import com.calinfo.naoaudit.catalogue.*;
import com.calinfo.naoaudit.common.DynamicListDto;
import com.calinfo.naoaudit.common.PaginationFactory;
import com.calinfo.naoaudit.common.exception.ApplicationSecurityException;
import com.calinfo.naoaudit.common.exception.BusinessException;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.CurrentActorService;
import com.calinfo.naoaudit.identity.IdentityProfileReadRepository;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Contrôle l'administration du portefeuille. Le verrou de mise à jour est partagé avec la réception
 * de mission ; OrganisationForm doit renvoyer la révision lue pour protéger une saisie concurrente. */
@Slf4j
@Service
class OrganisationServiceImpl implements OrganisationService {
    private final CurrentActorService identities;
    private final IdentityProfileReadRepository profiles;
    private final PortfolioReadRepository reads;
    private final PortfolioWriteRepository writes;
    private final PaginationFactory pages;
    private final OrganisationConverter converter = new OrganisationConverter();

    OrganisationServiceImpl(CurrentActorService identities, IdentityProfileReadRepository profiles,
            PortfolioReadRepository reads, PortfolioWriteRepository writes, PaginationFactory pages) {
        this.identities = identities;
        this.profiles = profiles;
        this.reads = reads;
        this.writes = writes;
        this.pages = pages;
    }

    @Override
    @Transactional(readOnly = true)
    public DynamicListDto<OrganisationResource> list(int start, int limit) {
        administrator();
        if (start < 0 || limit < 1 || limit > 200) throw new BusinessException("catalogue.pagination.invalid");
        var page = reads.findAllByOrderByNameAscIdAsc(pages.fromOffset(start, limit));
        log.debug("Portefeuille administratif consulté [début={}, limite={}, total={}]", start, limit, page.getTotalElements());
        return new DynamicListDto<>(page.map(converter::resource).getContent(), page.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public OrganisationResource read(String id) {
        administrator();
        return reads.findById(id).map(converter::resource).orElseThrow(() -> new OrganisationException("catalogue.missing"));
    }

    @Override
    @Transactional
    public OrganisationResource create(OrganisationResource input) {
        var actor = administrator();
        if (input.getId() == null || !input.getId().matches("[a-z0-9][a-z0-9-]{0,79}") || input.getRevision() != null)
            throw new BusinessException("catalogue.code.invalid");
        var row = new PortfolioEntity();
        row.setId(input.getId());
        try {
            return store(row, input, actor);
        } catch (DataIntegrityViolationException error) {
            // La PK arbitre aussi deux créations simultanées du même code. Seule une violation d'unicité
            // devient un conflit public ; les autres erreurs conservent le diagnostic technique central.
            if (error.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState()))
                throw new OrganisationException("catalogue.code.used");
            throw error;
        }
    }

    @Override
    @Transactional
    public OrganisationResource update(String id, OrganisationResource input) {
        var actor = administrator();
        if (!id.equals(input.getId())) throw new BusinessException("catalogue.code.invalid");
        var row = writes.findById(id).orElseThrow(() -> new OrganisationException("catalogue.missing"));
        // Le verrou couvre l'écriture mais pas la durée du formulaire. La révision protège cette fenêtre.
        if (!Objects.equals(row.getRevision(), input.getRevision())) {
            log.debug("Modification du portefeuille refusée [révisionPérimée=true]");
            throw new OrganisationException("catalogue.stale");
        }
        return store(row, input, actor);
    }

    private OrganisationResource store(PortfolioEntity row, OrganisationResource input, AuditActor actor) {
        if (input.getName() == null || input.getName().isBlank() || input.getName().strip().length() > 220
                || input.getApproved() == null || input.getMinistry() == null || input.getReferenceRequired() == null
                || (input.getReferenceRequired() && !input.getMinistry()))
            throw new BusinessException("catalogue.details.invalid");
        String head = input.getDivisionHead();
        if (head == null || head.isBlank() || head.length() > 120) throw new BusinessException("catalogue.head.invalid");
        String division;
        if (!input.getApproved() && head.equals(row.getDivisionHead())) {
            // Une désactivation doit rester possible après le départ du responsable historique.
            division = row.getDivision();
        } else {
            // Une division ne vient jamais du navigateur ; le profil local doit être actif et encore habilité.
            division = profiles.findById(head).filter(p -> p.eligibleInternalRoles().contains("DIVISION_HEAD"))
                    .map(p -> p.getDivision()).filter(d -> !d.isBlank() && d.length() <= 100)
                    .orElseThrow(() -> new BusinessException("catalogue.head.invalid"));
        }
        log.debug("Enregistrement du portefeuille [création={}, actif={}, ministère={}, feuilleRequise={}]",
                row.getRevision() == null, input.getApproved(), input.getMinistry(), input.getReferenceRequired());
        converter.apply(row, input, division);
        row.setChangedBy(actor.username());
        row.setChangedAt(Instant.now());
        return converter.resource(writes.saveAndFlush(row));
    }

    private AuditActor administrator() {
        var actor = identities.current();
        if (!actor.canManageOrganisations()) {
            log.debug("Administration du portefeuille refusée [externe={}]", actor.isAuditee());
            throw new ApplicationSecurityException("identity.admin.required");
        }
        return actor;
    }
}
