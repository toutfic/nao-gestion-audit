package com.calinfo.naoaudit.assignment;

import java.util.List;
import org.springframework.data.repository.Repository;

/** Demandes ordonnées du dossier dont le service a vérifié la visibilité. */
public interface RequestReadRepository extends Repository<RequestEntity, String> {
    List<RequestEntity> findByAssignmentIdOrderByCreatedAtAscIdAsc(String assignmentId);
}
