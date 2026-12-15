package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.Dto;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/** En-tête de demande ou de rapport : AssignmentDashboardView ouvre sa mission sans télécharger de pièce. */
@Getter @Setter @AllArgsConstructor
public class DashboardEntryDto implements Dto {
    private String id, assignmentId, reference, title;
    private Instant createdAt;
}
