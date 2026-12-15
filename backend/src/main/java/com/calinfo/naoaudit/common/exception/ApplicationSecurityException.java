package com.calinfo.naoaudit.common.exception;

import java.io.Serial;
import java.util.Objects;

/**
 * Signale un refus d'autorisation applicatif, traduit par défaut en HTTP 403.
 * Le code et ses arguments restent indépendants de la langue et du transport.
 * L'authentification 401 conserve le mécanisme de sécurité déjà intégré au projet.
 * Le tableau est copié à l'entrée et à la sortie ; ses objets ne sont pas clonés.
 */
public class ApplicationSecurityException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String code;
    private final Object[] arguments;

    public ApplicationSecurityException(String code, Object... arguments) {
        this(code, arguments, null);
    }

    public ApplicationSecurityException(String code, Object[] arguments, Throwable cause) {
        super(Objects.requireNonNull(code, "Le code de sécurité est obligatoire."), cause);
        this.code = code;
        this.arguments = Objects.requireNonNull(arguments, "Les arguments sont obligatoires.").clone();
    }

    public String getCode() {
        return code;
    }

    public Object[] getArguments() {
        return arguments.clone();
    }
}
