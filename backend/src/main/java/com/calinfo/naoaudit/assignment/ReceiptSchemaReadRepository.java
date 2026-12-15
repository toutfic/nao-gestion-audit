package com.calinfo.naoaudit.assignment;

import java.util.Optional;
import org.springframework.data.repository.Repository;

/** La dernière révision publiée constitue la définition applicable aux nouvelles réceptions. */
public interface ReceiptSchemaReadRepository extends Repository<ReceiptSchemaEntity, Long> {
    Optional<ReceiptSchemaEntity> findFirstByOrderByRevisionDesc();
}
