package com.calinfo.naoaudit.assignment;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Demande et réponse rattachées à la même mission pendant tout leur cycle. */
@Entity
@Table(name = "audit_request")
@Getter
@Setter
public class RequestEntity {
    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id")
    private AssignmentEntity assignment;

    private String question;

    private String answer;

    private Instant createdAt;

    private Instant answeredAt;
}
