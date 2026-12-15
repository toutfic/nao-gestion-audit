package com.calinfo.naoaudit.common.impl;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Implémentation interne de la fenêtre construite par {@link PaginationFactoryImpl}.
 * Chaque repository définit l'ordre stable de sa liste, y compris le départage des égalités.
 * Le décalage est positif ou nul et la taille de page strictement positive.
 * Aucun arrondi vers une frontière de page n'est appliqué à getOffset().
 * Pour un offset non multiple, getPageNumber() est seulement le quotient entier :
 * il ne permet pas de reconstruire l'offset. next/previousOrFirst déplacent la
 * fenêtre de pageSize éléments ; first/withPage repartent des frontières depuis zéro.
 * Les dépassements arithmétiques sont signalés plutôt que produire un offset négatif.
 */
final class OffsetPageable implements Pageable {

    private final long offset;
    private final int pageSize;

    OffsetPageable(long offset, int pageSize) {
        if (offset < 0) {
            throw new IllegalArgumentException("Le décalage doit être positif ou nul.");
        }
        if (pageSize < 1) {
            throw new IllegalArgumentException("La taille de page doit être strictement positive.");
        }
        this.offset = offset;
        this.pageSize = pageSize;
    }

    @Override
    public int getPageNumber() {
        return Math.toIntExact(offset / pageSize);
    }

    @Override
    public int getPageSize() {
        return pageSize;
    }

    @Override
    public long getOffset() {
        return offset;
    }

    @Override
    public Sort getSort() {
        return Sort.unsorted();
    }

    @Override
    public Pageable next() {
        return new OffsetPageable(Math.addExact(offset, pageSize), pageSize);
    }

    @Override
    public Pageable previousOrFirst() {
        return hasPrevious()
                ? new OffsetPageable(Math.max(0L, offset - pageSize), pageSize)
                : this;
    }

    @Override
    public Pageable first() {
        return new OffsetPageable(0L, pageSize);
    }

    @Override
    public Pageable withPage(int pageNumber) {
        if (pageNumber < 0) {
            throw new IllegalArgumentException("Le numéro de page doit être positif ou nul.");
        }
        return new OffsetPageable(Math.multiplyExact((long) pageNumber, pageSize), pageSize);
    }

    @Override
    public boolean hasPrevious() {
        return offset > 0;
    }
}
