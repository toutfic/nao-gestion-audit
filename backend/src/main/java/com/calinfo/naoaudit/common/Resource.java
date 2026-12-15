package com.calinfo.naoaudit.common;

/**
 * Porte l'identité typée d'un concept reconnu comme ressource par le modèle métier.
 * Le cycle de vie propre dans le SI se décide avant d'appliquer ce marqueur :
 * un simple id technique ne distingue pas une ressource d'une composante.
 * La ressource est aussi un objet de transfert ; elle ne définit ni table ni
 * stratégie de persistance. Le type et la nullabilité de l'identifiant suivent
 * le cycle de vie prévu par le projet, notamment avant une création.
 *
 * @param <T> type d'identifiant retenu pour cette représentation
 */
public interface Resource<T> extends Dto {

    /** Expose l'identité de la ressource, indépendamment de son stockage. */
    T getId();

    /** Permet de renseigner l'identité selon le contrat de transfert du projet. */
    void setId(T id);
}
