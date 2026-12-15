package com.calinfo.naoaudit.catalogue.impl;

import com.calinfo.naoaudit.catalogue.OrganisationResource;
import com.calinfo.naoaudit.catalogue.PortfolioEntity;

/** Copie seulement les valeurs sélectionnées et vérifiées par OrganisationServiceImpl ; aucune identité cliente ne devient auteur. */
final class OrganisationConverter {
    void apply(PortfolioEntity row, OrganisationResource input, String division) {
        row.setName(input.getName().strip());
        row.setDivision(division);
        row.setDivisionHead(input.getDivisionHead());
        row.setApproved(input.getApproved());
        row.setMinistry(input.getMinistry());
        row.setReferenceRequired(input.getReferenceRequired());
        // Un client antérieur qui ignore la revue documentaire conserve le circuit configuré.
        if (input.getReviewRequired() != null) row.setReviewRequired(input.getReviewRequired());
    }

    OrganisationResource resource(PortfolioEntity row) {
        var item = new OrganisationResource();
        item.setId(row.getId());
        item.setName(row.getName());
        item.setDivision(row.getDivision());
        item.setDivisionHead(row.getDivisionHead());
        item.setMinistry(row.isMinistry());
        item.setReferenceRequired(row.isReferenceRequired());
        item.setReviewRequired(row.isReviewRequired());
        item.setApproved(row.isApproved());
        item.setRevision(row.getRevision());
        item.setChangedAt(row.getChangedAt());
        item.setChangedBy(row.getChangedBy());
        return item;
    }
}
