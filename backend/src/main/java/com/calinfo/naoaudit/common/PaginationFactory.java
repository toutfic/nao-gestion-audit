package com.calinfo.naoaudit.common;

import org.springframework.data.domain.Pageable;

/**
 * Construit la fenêtre des registres de missions et de comptes à partir de leurs bornes validées.
 * Le premier élément est celui du décalage exact, même en milieu de page. Chaque repository garde
 * la maîtrise de son ordre en base et ne reçoit aucun tri supplémentaire.
 */
public interface PaginationFactory {
    Pageable fromOffset(long offset, int pageSize);
}
