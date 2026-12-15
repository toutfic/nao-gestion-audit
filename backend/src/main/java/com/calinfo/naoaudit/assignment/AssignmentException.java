package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.exception.BusinessException;

/** L'échec annule la transaction ; le statut HTTP correspondant appartient au contrôleur de frontière. */
public class AssignmentException extends BusinessException {
    public AssignmentException(String code) {
        super(code);
    }

    /** La cause reste dans le diagnostic serveur et seul le code stable traverse le contrat HTTP. */
    public AssignmentException(String code, Throwable cause) {
        super(code, new Object[0], cause);
    }

    public static AssignmentException missing() {
        return new AssignmentException("audit.not-found");
    }
}
