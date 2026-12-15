package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.common.DynamicListDto;
import com.calinfo.naoaudit.common.PaginationFactory;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.CurrentActorService;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calcule les volumes en base sous le même AssignmentScope que le registre. Une lecture du tableau
 * fige ensemble les volumes par étape, les premiers éléments et les totaux de chaque file.
 * Un clic ultérieur relit les droits et les données à cet instant.
 */
@Service
@Slf4j
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class DashboardServiceImpl implements DashboardService {
    private final CurrentActorService identities;
    private final AssignmentReadRepository assignments;
    private final PaginationFactory pagination;

    DashboardServiceImpl(CurrentActorService identities, AssignmentReadRepository assignments, PaginationFactory pagination) {
        this.identities = identities;
        this.assignments = assignments;
        this.pagination = pagination;
    }

    @Override
    public DashboardDto read() {
        var actor = identities.current();
        var visibility = AssignmentScope.of(actor).visibility();
        // Un profil externe mal rattaché reçoit un tableau vide, même en présence d'un rôle de bureau.
        List<AssignmentReadRepository.StageCount> stages = switch (visibility) {
            case ORGANISATION_ABSENTE -> List.of();
            case ORGANISATION -> assignments.countPortfolioStages(actor.organisation());
            case REGISTRE -> assignments.countStages();
            case AFFECTATIONS -> assignments.countAssignedStages(actor.username(), actor.division(), actor.roles());
        };
        log.debug("Pilotage des missions [périmètre={}, étapesReprésentées={}]", visibility, stages.size());
        var bounds = pagination.fromOffset(0, 5);
        return new DashboardDto(stages.stream().collect(Collectors.toMap(
                AssignmentReadRepository.StageCount::getStatus, AssignmentReadRepository.StageCount::getTotal)),
                entries(actor, visibility, true, bounds), entries(actor, visibility, false, bounds));
    }

    @Override
    public DynamicListDto<DashboardEntryDto> list(String kind, int start, int limit) {
        var actor = identities.current();
        boolean requests = "open-requests".equals(kind);
        // La valeur libre du navigateur ne devient jamais un champ, un prédicat ou un tri SQL.
        if ((!requests && !"issued-reports".equals(kind)) || start < 0 || limit < 1 || limit > 200) {
            log.debug("File de pilotage refusée [typeReconnu={}, début={}, limite={}]",
                    requests || "issued-reports".equals(kind), start, limit);
            throw new AssignmentException("audit.filter.invalid");
        }
        return entries(actor, AssignmentScope.of(actor).visibility(), requests, pagination.fromOffset(start, limit));
    }

    private DynamicListDto<DashboardEntryDto> entries(AuditActor actor, AssignmentScope.Visibility visibility,
            boolean requests, Pageable bounds) {
        // Le lot et son total partagent les mêmes filtres de visibilité au niveau du repository.
        Page<DashboardEntryDto> page = switch (visibility) {
            case ORGANISATION_ABSENTE -> Page.empty(bounds);
            case ORGANISATION -> requests ? assignments.findOpenPortfolioRequests(actor.organisation(), bounds)
                    : assignments.findIssuedPortfolioReports(actor.organisation(), bounds);
            case REGISTRE -> requests ? assignments.findOpenRequests(bounds) : assignments.findIssuedReports(bounds);
            case AFFECTATIONS -> requests
                    ? assignments.findOpenAssignedRequests(actor.username(), actor.division(), actor.roles(), bounds)
                    : assignments.findIssuedAssignedReports(actor.username(), actor.division(), actor.roles(), bounds);
        };
        log.debug("Lecture de file [demandes={}, périmètre={}, début={}, limite={}, total={}]",
                requests, visibility, bounds.getOffset(), bounds.getPageSize(), page.getTotalElements());
        return new DynamicListDto<>(page.getContent(), page.getTotalElements());
    }
}
