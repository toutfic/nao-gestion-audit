package com.calinfo.naoaudit.catalogue.impl;

import com.calinfo.naoaudit.common.exception.BusinessException;

/** Conflit ou disparition de la fiche que le client administrait ; le formulaire conserve ses valeurs saisies. */
final class OrganisationException extends BusinessException {
    OrganisationException(String code) { super(code); }
}
