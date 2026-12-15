package com.calinfo.naoaudit.assignment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Le détail et le téléchargement vérifient la même règle de communication à l'organisme. */
public interface DocumentReadRepository extends Repository<DocumentEntity, String> {
    // La dérivation ne sait pas distribuer un identifiant unique de dossier sur les trois motifs
    // de communication. Ce regroupement concerne la lecture des en-têtes comme celle du contenu.
    String RELEASED = """
            d.assignment.id = :assignmentId and (d.kind = 'FINANCIAL_STATEMENT'
             or (d.kind = 'EVIDENCE' and d.externalOrigin = true) or d.state = 'ISSUED')
            """;

    /** La fiche peut contenir beaucoup de pièces de 10 Mio. Cette projection exclut leurs octets du SELECT. */
    interface Header {
        String getId();
        String getName();
        String getKind();
        String getRequestId();
        String getState();
        Instant getCreatedAt();
        String getCreatedBy();
        String getSubmittedBy();
    }

    List<Header> findHeadersByAssignmentIdOrderByCreatedAtAscIdAsc(String assignmentId);

    Optional<DocumentEntity> findByAssignmentIdAndId(String assignmentId, String id);

    /** RegistryPackageServiceImpl emprunte les octets d'une seule pièce du dossier déjà autorisé.
     * La projection scalaire évite de conserver des entités binaires dans une session Hibernate. */
    @Query("select d.content from DocumentEntity d where d.assignment.id = :assignmentId and d.id = :id")
    Optional<byte[]> findPackageContent(String assignmentId, String id);

    /** La disjonction de communication est identique à celle du téléchargement ; la projection reste sans octets. */
    @Query("select d.id as id, d.name as name, d.kind as kind, d.requestId as requestId, "
            + "d.state as state, d.createdAt as createdAt from DocumentEntity d where " + RELEASED + " order by d.createdAt, d.id")
    List<Header> findReleasedHeaders(String assignmentId);

    /** Garde les mêmes conditions de communication pour une requête directe par identifiant. */
    @Query("select d from DocumentEntity d where d.id = :id and " + RELEASED)
    Optional<DocumentEntity> findReleasedById(String assignmentId, String id);
}
