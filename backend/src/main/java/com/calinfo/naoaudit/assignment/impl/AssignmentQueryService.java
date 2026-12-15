package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.common.DynamicListDto;
import com.calinfo.naoaudit.common.PaginationFactory;
import com.calinfo.naoaudit.identity.AuditActor;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * Assemble le dossier dans la transaction de l'appelant. La visibilité de la racine est vérifiée
 * avant toute lecture des enfants ; l'organisme ne reçoit ni historique interne ni brouillons.
 * Les diagnostics utilisent le périmètre appliqué et les tailles des lots déjà matérialisés.
 */
@Slf4j
@Service
class AssignmentQueryService {
    private final AssignmentReadRepository assignments;
    private final RequestReadRepository requests;
    private final DocumentReadRepository documents;
    private final AssignmentEventReadRepository events;
    private final PaginationFactory pagination;
    private final AssignmentConverter converter = new AssignmentConverter();

    AssignmentQueryService(AssignmentReadRepository assignments, RequestReadRepository requests,
            DocumentReadRepository documents, AssignmentEventReadRepository events, PaginationFactory pagination) {
        this.assignments = assignments;
        this.requests = requests;
        this.documents = documents;
        this.events = events;
        this.pagination = pagination;
    }

    DynamicListDto<AssignmentResource> list(AuditActor actor, int start, int limit, String search, String status) {
        if (start < 0 || limit < 1 || limit > 200 || search.length() > 200 || status.length() > 40) {
            // Les longueurs suffisent au diagnostic ; la recherche et le statut sont des entrées libres.
            log.debug("Liste des missions refusée [début={}, limite={}, limiteMax=200, longueurRecherche={}, "
                            + "rechercheMax=200, longueurStatut={}, statutMax=40]",
                    start, limit, search == null ? null : search.length(), status == null ? null : status.length());
            throw new AssignmentException("audit.filter.invalid");
        }
        var scope = AssignmentScope.of(actor);
        Pageable bounds = pagination.fromOffset(start, limit);
        String text = search.strip();
        var visibility = scope.visibility();
        // Ces deux indicateurs et le périmètre désignent exactement la variante du repository.
        log.debug("Sélection des missions [périmètre={}, rechercheActive={}, statutActif={}, début={}, limite={}]",
                visibility, !text.isEmpty(), !status.isEmpty(), start, limit);
        Page<AssignmentEntity> page = switch (visibility) {
            case ORGANISATION_ABSENTE -> Page.empty(bounds);
            case ORGANISATION -> organisationPage(scope.organisation(), text, status, bounds);
            case REGISTRE -> registerPage(text, status, bounds);
            case AFFECTATIONS -> staffPage(actor, text, status, bounds);
        };
        var data = page.stream()
                .map(a -> converter.summary(a, !scope.external())).toList();
        long total = page.getTotalElements();
        log.debug("Page des missions préparée [début={}, limite={}, lot={}, totalAutorisé={}]", start, limit, data.size(), total);
        return new DynamicListDto<>(data, total);
    }

    /** Le statut vide et la recherche blanche signifient une absence de filtre à la frontière HTTP. */
    private Page<AssignmentEntity> registerPage(String text, String status, Pageable bounds) {
        if (text.isEmpty()) {
            return status.isEmpty() ? assignments.findAllByOrderByUpdatedAtDescIdAsc(bounds)
                    : assignments.findByStatusOrderByUpdatedAtDescIdAsc(status, bounds);
        }
        return status.isEmpty() ? assignments.findByRegisterText(text, bounds)
                : assignments.findByStatusAndRegisterText(status, text, bounds);
    }

    private Page<AssignmentEntity> organisationPage(String organisation, String text, String status, Pageable bounds) {
        if (text.isEmpty()) {
            return status.isEmpty() ? assignments.findByPortfolioIdOrderByUpdatedAtDescIdAsc(organisation, bounds)
                    : assignments.findByPortfolioIdAndStatusOrderByUpdatedAtDescIdAsc(organisation, status, bounds);
        }
        return status.isEmpty() ? assignments.findByPortfolioAndRegisterText(organisation, text, bounds)
                : assignments.findByPortfolioAndStatusAndRegisterText(organisation, status, text, bounds);
    }

    private Page<AssignmentEntity> staffPage(AuditActor actor, String text, String status, Pageable bounds) {
        var username = actor.username();
        var division = actor.division();
        var roles = actor.roles();
        if (text.isEmpty()) {
            return status.isEmpty() ? assignments.findAssigned(username, division, roles, bounds)
                    : assignments.findAssignedByStatus(username, division, roles, status, bounds);
        }
        return status.isEmpty() ? assignments.findAssignedByRegisterText(username, division, roles, text, bounds)
                : assignments.findAssignedByStatusAndRegisterText(username, division, roles, status, text, bounds);
    }

    AssignmentEntity visible(AuditActor actor, String id) {
        var scope = AssignmentScope.of(actor);
        var visibility = scope.visibility();
        Optional<AssignmentEntity> mission = switch (visibility) {
            case ORGANISATION_ABSENTE -> Optional.empty();
            case ORGANISATION -> assignments.findByIdAndPortfolioId(id, scope.organisation());
            case REGISTRE -> assignments.findById(id);
            case AFFECTATIONS -> assignments.findAssignedById(id, actor.username(), actor.division(), actor.roles());
        };
        log.debug("Visibilité de la mission [périmètre={}, missionDansPérimètre={}]", visibility, mission.isPresent());
        return mission.orElseThrow(AssignmentException::missing);
    }

    AssignmentResource detail(AuditActor actor, AssignmentEntity mission) {
        boolean external = actor.isAuditee();
        var result = converter.summary(mission, !external);
        // Le formulaire d'origine reste lisible après une publication ou un archivage ; les données viennent de la réception.
        if (mission.getReceiptSnapshot() != null) result.setReceiptFields(ReceiptSchemaCodec.read(mission.getReceiptSnapshot()));
        if (!external) {
            result.setPlan(mission.getPlan());
            result.setRegistryReference(mission.getRegistryReference());
            // AssignmentView utilise cette capacité pour le lien de téléchargement. Le service de versement
            // revérifie les mêmes deux conditions avant de transmettre les pièces internes.
            result.setRegistryPackageAvailable(AssignmentPolicy.registryPackageReader(actor)
                    && AssignmentPolicy.isFiled(mission.getStatus(), mission.getRegistryReference()));
            result.setHistory(events.findByAssignmentIdOrderByIdDesc(mission.getId()).stream().map(converter::event).toList());
        }
        result.setRequests(requests.findByAssignmentIdOrderByCreatedAtAscIdAsc(mission.getId()).stream().map(converter::request).toList());
        var headers = external ? documents.findReleasedHeaders(mission.getId())
                : documents.findHeadersByAssignmentIdOrderByCreatedAtAscIdAsc(mission.getId());
        // Une version a son propre auteur et son propre soumissionnaire. Aucune identité interne ne figure
        // dans le JSON d'une pièce ; AssignmentPolicy utilise ce booléen pour la version concernée.
        result.setDocuments(headers.stream().map(h -> converter.document(h,
                !external && h.getCreatedBy() != null && h.getSubmittedBy() != null
                        && !actor.username().equals(h.getCreatedBy()) && !actor.username().equals(h.getSubmittedBy()))).toList());
        result.setActions(AssignmentPolicy.actions(actor, result, mission.getSubmittedBy()));
        log.debug("Fiche de mission préparée [historiqueInterne={}, piècesCommunicablesSeules={}, demandes={}, pièces={}]",
                !external, external, result.getRequests().size(), headers.size());
        return result;
    }

    AuditFile download(AuditActor actor, String id, String documentId) {
        var mission = visible(actor, id);
        boolean external = actor.isAuditee();
        var permitted = external ? documents.findReleasedById(mission.getId(), documentId)
                : documents.findByAssignmentIdAndId(mission.getId(), documentId);
        log.debug("Téléchargement de pièce [piècesCommunicablesSeules={}, pièceVisibleDansMission={}]",
                external, permitted.isPresent());
        var document = permitted.orElseThrow(AssignmentException::missing);
        return new AuditFile(document.getName(), document.getContent());
    }
}
