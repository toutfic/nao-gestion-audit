package com.calinfo.naoaudit.assignment;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Journal append-only des publications, y compris l'identité qui a rendu la configuration applicable. */
@Getter @Setter @Entity @Table(name = "audit_receipt_form")
public class ReceiptSchemaEntity {
    @Id private Long revision;
    private String definition;
    private String publishedBy;
    private Instant publishedAt;
}
