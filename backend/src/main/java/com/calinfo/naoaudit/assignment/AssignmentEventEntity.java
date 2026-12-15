package com.calinfo.naoaudit.assignment;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Trace chronologique insérée dans la transaction de la décision, sans mise à jour ultérieure. */
@Entity
@Table(name = "audit_event")
@Getter
@Setter
public class AssignmentEventEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "event_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id")
    private AssignmentEntity assignment;

    private String action;

    private String actor;

    @Column(name = "event_at")
    private Instant at;

    private String detail;
}
