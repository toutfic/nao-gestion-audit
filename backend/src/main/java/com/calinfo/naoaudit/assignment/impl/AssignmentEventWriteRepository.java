package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentEventEntity;
import org.springframework.data.repository.Repository;

/** Le service de mission est seul responsable des ajouts dans le journal transactionnel. */
interface AssignmentEventWriteRepository extends Repository<AssignmentEventEntity, Long> {
    AssignmentEventEntity save(AssignmentEventEntity event);
}
