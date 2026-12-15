package com.calinfo.naoaudit.common.impl;

import com.calinfo.naoaudit.common.PaginationFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/** Centralise la construction de l'adaptateur interne partagé par les deux domaines. */
@Component
class PaginationFactoryImpl implements PaginationFactory {
    @Override
    public Pageable fromOffset(long offset, int pageSize) {
        return new OffsetPageable(offset, pageSize);
    }
}
