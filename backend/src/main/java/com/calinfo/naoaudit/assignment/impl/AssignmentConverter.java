package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.assignment.AssignmentResource.*;
import java.util.List;

/** Copie les représentations métier après décision du service sur les champs visibles. */
final class AssignmentConverter {
    AssignmentResource summary(AssignmentEntity source, boolean internal) {
        var result = new AssignmentResource();
        result.setId(source.getId());
        result.setReference(source.getReference());
        result.setOrganisationId(source.getPortfolio().getId());
        result.setOrganisation(source.getOrganisationName());
        result.setDivision(source.getDivision());
        result.setMinistry(source.isMinistry());
        result.setReferenceRequired(source.isReferenceRequired());
        result.setReviewRequired(source.isReviewRequired());
        result.setPeriod(source.getPeriod());
        result.setStatus(source.getStatus());
        result.setUpdatedAt(source.getUpdatedAt());
        // Le périmètre vient d'AssignmentQueryService : un organisme ne reçoit ni l'équipe ni sa collection chargée à la demande.
        if (internal) {
            result.setDivisionHead(source.getDivisionHead());
            result.setTeamLeader(source.getTeamLeader());
            result.setAuditors(source.getAuditors().stream().sorted().toList());
        }
        return result;
    }

    RequestDto request(RequestEntity source) {
        return new RequestDto(source.getId(), source.getQuestion(), source.getAnswer(),
                source.getAnsweredAt() == null ? "OPEN" : "ANSWERED", source.getCreatedAt(), source.getAnsweredAt());
    }

    DocumentDto document(DocumentReadRepository.Header source, boolean independentReviewer) {
        return new DocumentDto(source.getId(), source.getName(), source.getKind(),
                source.getRequestId(), source.getState(), source.getCreatedAt(), independentReviewer, List.of());
    }

    EventDto event(AssignmentEventEntity source) {
        return new EventDto(source.getAction(), source.getActor(), source.getAt(), source.getDetail());
    }
}
