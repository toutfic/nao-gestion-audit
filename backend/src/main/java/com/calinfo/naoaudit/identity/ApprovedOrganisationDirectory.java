package com.calinfo.naoaudit.identity;

/** Contrat minimal fourni par le catalogue : une habilitation externe cible un organisme déjà approuvé. */
public interface ApprovedOrganisationDirectory {
    boolean existsByIdAndApprovedTrue(String id);
}
