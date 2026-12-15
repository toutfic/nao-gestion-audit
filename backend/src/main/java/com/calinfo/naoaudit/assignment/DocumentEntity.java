package com.calinfo.naoaudit.assignment;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Pièce binaire du dossier. Son origine est indépendante de son rattachement à une demande. */
@Entity
@Table(name = "audit_document")
@Getter
@Setter
public class DocumentEntity {
    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id")
    private AssignmentEntity assignment;

    private String kind;

    private String state;

    private String requestId;

    private String name;

    @Column(name = "content_bytes")
    private byte[] content;

    private boolean externalOrigin;

    private Instant createdAt;

    /** La séparation entre auteur de la version, déposant au comité et réviseur résiste au cumul de rôles. */
    private String createdBy;
    private String submittedBy;
}
