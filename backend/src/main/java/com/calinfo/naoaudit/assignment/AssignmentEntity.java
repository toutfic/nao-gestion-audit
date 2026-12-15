package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.catalogue.PortfolioEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.BatchSize;
import lombok.Getter;
import lombok.Setter;

/** Racine transactionnelle du dossier. Les membres sont une composante sans cycle de vie indépendant. */
@Entity
@Table(name = "audit_assignment")
@Getter
@Setter
public class AssignmentEntity {
    @Id
    private String id;

    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organisation_id")
    private PortfolioEntity portfolio;

    /** Copie à la réception : un changement de raison sociale n'altère pas la fiche d'audit transmise. */
    private String organisationName;

    private String division;

    private String divisionHead;

    private boolean ministry;

    private boolean referenceRequired;
    private boolean reviewRequired;

    private String period;

    private String status;

    private String teamLeader;

    private String plan;

    private String submittedBy;

    @Column(name = "registry_ref")
    private String registryReference;

    private Instant updatedAt;

    private String receiptActor;

    private String receiptKey;

    private String receiptDigest;
    private String receiptSnapshot;

    @ElementCollection
    @CollectionTable(name = "audit_member", joinColumns = @JoinColumn(name = "assignment_id"))
    @Column(name = "username")
    @BatchSize(size = 200)
    private Set<String> auditors = new HashSet<>();
}
