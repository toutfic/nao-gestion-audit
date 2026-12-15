package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.RequestEntity;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Une réponse ne peut viser qu'une demande ouverte de la mission verrouillée. */
interface RequestWriteRepository extends Repository<RequestEntity, String> {
    RequestEntity save(RequestEntity request);
    Optional<RequestEntity> findByAssignmentIdAndIdAndAnsweredAtIsNull(String assignmentId, String id);
}
