package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.DocumentEntity;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Les changements d'état ne relisent pas le contenu binaire du document. */
interface DocumentWriteRepository extends Repository<DocumentEntity, String> {
    DocumentEntity save(DocumentEntity document);

    /** La transition conditionnelle doit mettre à jour l'état et vérifier l'ancien en une seule opération ;
     * les méthodes dérivées ne proposent pas de mise à jour de colonne sous condition. */
    @Modifying
    @Query("""
            update DocumentEntity d set d.state = :state where d.id = :id and d.assignment.id = :assignmentId
                and d.state = :before
            """)
    int changeState(String assignmentId, String id, String before, String state);

    /** Le visa s'applique à la version précise et oblige le comité à être distinct du soumissionnaire comme de l'auteur. */
    @Modifying
    @Query("""
            update DocumentEntity d set d.state = 'IN_REVIEW', d.submittedBy = :actor
            where d.id = :id and d.assignment.id = :assignmentId and d.state in ('DRAFT','UPLOADED')
            """)
    int submitForReview(String assignmentId, String id, String actor);
}
