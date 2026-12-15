package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Le service verrouille la racine avant toute lecture servant à autoriser une mutation de ses enfants. */
interface AssignmentWriteRepository extends Repository<AssignmentEntity, String> {
    AssignmentEntity save(AssignmentEntity entity);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AssignmentEntity> findById(String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AssignmentEntity> findByIdAndPortfolioId(String id, String portfolioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AssignmentEntity> findByIdAndDivisionHeadAndDivision(String id, String username, String division);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AssignmentEntity> findByIdAndTeamLeader(String id, String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AssignmentEntity> findByIdAndAuditorsContaining(String id, String username);

    /** L'heure de la transaction en base reste commune aux décisions, pièces et au classement multi-postes.
     * Ce scalaire est fourni par le SGBD, indépendamment de toute entité à partir de laquelle dériver une lecture. */
    @Query("select instant")
    Instant transactionTime();

    // Le numéro de référence est issu d'une séquence existante distincte de la clé UUID.
    // La fonction PostgreSQL appelée par HQL conserve ses valeurs au fil des migrations et des redémarrages.
    @Query("select cast(function('nextval', 'audit_reference_seq') as Long)")
    long nextReference();
}
