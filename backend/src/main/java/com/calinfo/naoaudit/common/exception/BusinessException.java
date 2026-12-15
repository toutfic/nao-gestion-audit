package com.calinfo.naoaudit.common.exception;

import java.io.Serial;
import java.util.Objects;

/**
 * Signale une règle métier refusant une opération, sans dépendance au transport.
 * Chaque domaine spécialise cette base commune sans dépendre d'un autre métier.
 * Le code stable et ses paramètres publics sont transmis sans traduction au client.
 * Un canal sans rendu client peut traduire séparément son contenu côté serveur.
 * Les copies défensives protègent la structure du tableau, pas les objets contenus ;
 * fournir des valeurs d'argument appropriées au message public et à sa durée de vie.
 */
public class BusinessException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String code;
    private final Object[] arguments;

    public BusinessException(String code, Object... arguments) {
        this(code, arguments, null);
    }

    public BusinessException(String code, Object[] arguments, Throwable cause) {
        super(Objects.requireNonNull(code, "Le code métier est obligatoire."), cause);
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
