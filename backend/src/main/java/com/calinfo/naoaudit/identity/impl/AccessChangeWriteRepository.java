package com.calinfo.naoaudit.identity.impl;

import com.calinfo.naoaudit.identity.AccessChangeEntity;
import org.springframework.data.repository.Repository;

/** Le journal d'habilitation accepte de nouvelles décisions ; il n'expose aucune suppression. */
interface AccessChangeWriteRepository extends Repository<AccessChangeEntity, Long> {
    AccessChangeEntity save(AccessChangeEntity entry);
}
