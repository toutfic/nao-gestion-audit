package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.ReceiptSchemaEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

/** Les publications se sérialisent sur la révision zéro immuable ; le verrou ne concerne pas les lectures des missions. */
interface ReceiptSchemaWriteRepository extends Repository<ReceiptSchemaEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ReceiptSchemaEntity> findByRevision(long revision);
    ReceiptSchemaEntity save(ReceiptSchemaEntity entity);
}
