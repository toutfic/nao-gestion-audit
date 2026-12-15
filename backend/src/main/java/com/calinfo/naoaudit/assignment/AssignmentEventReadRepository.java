package com.calinfo.naoaudit.assignment;

import java.util.List;
import org.springframework.data.repository.Repository;

/** Le numéro d'insertion départage même des décisions horodatées au même instant. */
public interface AssignmentEventReadRepository extends Repository<AssignmentEventEntity, Long> {
    List<AssignmentEventEntity> findByAssignmentIdOrderByIdDesc(String assignmentId);
}
