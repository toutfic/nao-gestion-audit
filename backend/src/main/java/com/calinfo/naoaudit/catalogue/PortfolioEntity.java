package com.calinfo.naoaudit.catalogue;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;
import lombok.Getter;
import lombok.Setter;

/**
 * Entrée du portefeuille des organismes. À la réception, AssignmentServiceImpl.create()
 * copie la division et les obligations de production sur la mission pour préserver son routage historique.
 * Le nom est également copié : seule la fiche du catalogue suit les renommages.
 */
@Entity
@Table(name = "audit_portfolio")
@BatchSize(size = 200)
@Getter
@Setter
public class PortfolioEntity {
    @Id
    private String id;

    @Version
    private Long revision;

    /** Les organismes préchargés n'ont pas d'auteur de modification dans l'application. */
    private String changedBy;
    private java.time.Instant changedAt;

    private String name;

    private String division;

    private String divisionHead;

    private boolean approved;

    private boolean ministry;

    private boolean referenceRequired;
    private boolean reviewRequired;
}
