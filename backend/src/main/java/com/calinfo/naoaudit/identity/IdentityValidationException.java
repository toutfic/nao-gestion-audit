package com.calinfo.naoaudit.identity;

import com.calinfo.naoaudit.common.exception.BusinessException;

/** Entrée d'administration invalide ; le gestionnaire commun transmet le code stable à Angular. */
public class IdentityValidationException extends BusinessException {
    public IdentityValidationException(String code) {
        super(code);
    }
}
