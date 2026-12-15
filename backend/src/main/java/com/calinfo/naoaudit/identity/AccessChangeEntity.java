package com.calinfo.naoaudit.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CurrentTimestamp;
import org.hibernate.annotations.SourceType;

/**
 * Trace de la suspension ou de la réactivation. Les noms historiques sont indépendants
 * du profil courant et la base horodate la décision dans la transaction de changement.
 */
@Entity
@Table(name = "identity_access_change")
public class AccessChangeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CurrentTimestamp(event = org.hibernate.generator.EventType.INSERT, source = SourceType.DB)
    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    @Column(nullable = false)
    private String actor;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false)
    private boolean enabled;

    private String grantedRoles;
    private String grantedDivision;
    private String grantedOrganisation;

    /** Un instantané de l'habilitation laisse l'historique lisible si le profil change à nouveau. */
    public AccessChangeEntity(String actor, IdentityProfileEntity target) {
        this(actor, target.getUsername(), target.isEnabled());
        grantedRoles = target.getStoredRoles();
        grantedDivision = target.getDivision();
        grantedOrganisation = target.getOrganisation();
    }

    protected AccessChangeEntity() {
    }

    public AccessChangeEntity(String actor, String username, boolean enabled) {
        this.actor = actor;
        this.username = username;
        this.enabled = enabled;
    }
}
