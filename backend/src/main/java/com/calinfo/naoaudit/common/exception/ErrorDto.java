package com.calinfo.naoaudit.common.exception;

import com.calinfo.naoaudit.common.Dto;
import java.io.Serial;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * Transmet au front interne le code stable et les paramètres de sa traduction.
 * Aucun message humain ni diagnostic interne ne fait partie du contrat HTTP.
 * Le producteur fournit uniquement des valeurs destinées au client ; cette ultime
 * défense neutralise les objets complexes en null sans décaler les paramètres.
 * Les secrets ou diagnostics déjà placés dans une String ne sont pas détectables ici.
 */
@Getter
@Setter
public class ErrorDto implements Dto {

    @Serial
    private static final long serialVersionUID = 1L;

    private String code;
    private List<Object> arguments = new ArrayList<>();

    public ErrorDto() {
    }

    public ErrorDto(String code, Object[] arguments) {
        this.code = code;
        setArguments(arguments == null ? List.of() : Arrays.asList(arguments.clone()));
    }

    /** La liste renvoyée ne permet pas de modifier l'état du contrat transmis. */
    public List<Object> getArguments() {
        return new ArrayList<>(arguments);
    }

    /** Copie les paramètres publics et conserve la position des valeurs neutralisées. */
    public void setArguments(List<Object> arguments) {
        List<Object> copy = new ArrayList<>();
        if (arguments != null) {
            for (Object argument : arguments) {
                copy.add(publicArgument(argument));
            }
        }
        this.arguments = copy;
    }

    /**
     * Seuls les scalaires JSON usuels et immuables sortent ; aucune conversion
     * toString d'un objet arbitraire ne peut sérialiser une entité ou une cause.
     */
    private static Object publicArgument(Object argument) {
        if (argument == null) {
            return null;
        }
        Class<?> type = argument.getClass();
        if (type == String.class || type == Boolean.class
                || type == Byte.class || type == Short.class || type == Integer.class
                || type == Long.class || type == BigInteger.class || type == BigDecimal.class) {
            return argument;
        }
        if (type == Float.class && Float.isFinite((Float) argument)) {
            return argument;
        }
        if (type == Double.class && Double.isFinite((Double) argument)) {
            return argument;
        }
        return null;
    }
}
