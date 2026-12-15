package com.calinfo.naoaudit.assignment;

import java.util.Optional;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Le registre possède trois périmètres distincts : toutes les missions, un organisme ou les
 * affectations du personnel. Le service choisit ensuite parmi les quatre combinaisons de filtres.
 * Les champs de tri et la clé de départage sont fixés ici ; Spring Data applique les mêmes
 * critères à la page et à son total. L'appelant fournit un Pageable sans tri, construit à partir
 * des bornes validées. La recherche par organisme conserve le nom figé lors de la réception.
 */
public interface AssignmentReadRepository extends Repository<AssignmentEntity, String> {
    String SELECT = "select a from AssignmentEntity a where ";
    String COUNT = "select count(a) from AssignmentEntity a where ";
    String ORDER = " order by a.updatedAt desc, a.id asc";
    String PORTFOLIO = "a.portfolio.id = :portfolioId";
    String STATUS = "a.status = :status";

    // La dérivation ne sait pas réutiliser un même paramètre dans les deux comparaisons.
    // locate sur les valeurs en minuscules conserve la comparaison historique et traite %, _ et !
    // comme des caractères ordinaires dans tous les périmètres.
    String TEXT = "(locate(lower(:text), lower(a.reference)) > 0 or locate(lower(:text), lower(a.organisationName)) > 0)";

    // Les affectations sont réparties entre deux colonnes et une collection. Leur union nommée
    // n'est pas dérivable. La division contraint uniquement la responsabilité de chef de division.
    // Le test d'appartenance conserve une seule mission même lorsqu'une personne y exerce deux rôles.
    String STAFF = """
            a.id in (
                select duty.missionId from (
                    select h.id as missionId, 'DIVISION_HEAD' as roleName from AssignmentEntity h
                        where h.divisionHead = :username and h.division = :division
                    union all
                    select t.id as missionId, 'TEAM_LEADER' as roleName from AssignmentEntity t
                        where t.teamLeader = :username
                    union all
                    select m.id as missionId, 'AUDITOR' as roleName from AssignmentEntity m
                        where :username member of m.auditors
                ) duty where duty.roleName in :roles
            )
            """;

    Optional<AssignmentEntity> findById(String id);
    Optional<AssignmentEntity> findByIdAndPortfolioId(String id, String portfolioId);

    /** Le détail applique la même union des responsabilités que le registre du personnel. */
    @Query(SELECT + "a.id = :id and " + STAFF)
    Optional<AssignmentEntity> findAssignedById(String id, String username, String division, Set<String> roles);

    Optional<AssignmentEntity> findByPortfolioIdAndReceiptActorAndReceiptKey(String organisationId, String username, String key);

    /** Seules les étapes représentées remontent de la base. La vue affiche zéro pour les autres. */
    interface StageCount {
        String getStatus();
        long getTotal();
    }

    // Le regroupement, les en-têtes d'objets enfants et le tri des files ne sont pas dérivables.
    // Toutes les variantes emploient exactement le périmètre de la racine a utilisé par le registre.
    String STAGES = "select a.status as status, count(a) as total from AssignmentEntity a";
    String GROUP_STAGES = " group by a.status";
    @Query(STAGES + GROUP_STAGES)
    List<StageCount> countStages();
    @Query(STAGES + " where " + PORTFOLIO + GROUP_STAGES)
    List<StageCount> countPortfolioStages(String portfolioId);
    @Query(STAGES + " where " + STAFF + GROUP_STAGES)
    List<StageCount> countAssignedStages(String username, String division, Set<String> roles);

    // Une demande reste en attente jusqu'à l'horodatage de réponse enregistré par AssignmentServiceImpl.
    // Une ligne identifie la demande, même si la mission contient d'autres demandes ; la plus ancienne passe en tête.
    String REQUESTS = " from RequestEntity r join r.assignment a where r.answeredAt is null";
    String REQUEST_HEADERS = "select new com.calinfo.naoaudit.assignment.DashboardEntryDto("
            + "r.id, a.id, a.reference, substring(r.question, 1, 180), r.createdAt)" + REQUESTS;
    String REQUEST_ORDER = " order by r.createdAt asc, r.id asc";
    @Query(value = REQUEST_HEADERS + REQUEST_ORDER, countQuery = "select count(r)" + REQUESTS)
    Page<DashboardEntryDto> findOpenRequests(Pageable bounds);
    @Query(value = REQUEST_HEADERS + " and " + PORTFOLIO + REQUEST_ORDER,
            countQuery = "select count(r)" + REQUESTS + " and " + PORTFOLIO)
    Page<DashboardEntryDto> findOpenPortfolioRequests(String portfolioId, Pageable bounds);
    @Query(value = REQUEST_HEADERS + " and " + STAFF + REQUEST_ORDER,
            countQuery = "select count(r)" + REQUESTS + " and " + STAFF)
    Page<DashboardEntryDto> findOpenAssignedRequests(String username, String division, Set<String> roles, Pageable bounds);

    // La version émise est communicable à l'organisme ; ses brouillons et ses octets restent hors du SELECT.
    // La date disponible sur la pièce représente sa création, pas la date de décision d'émission.
    String REPORTS = " from DocumentEntity d join d.assignment a where d.kind = 'AUDIT_REPORT' and d.state = 'ISSUED'";
    String REPORT_HEADERS = "select new com.calinfo.naoaudit.assignment.DashboardEntryDto("
            + "d.id, a.id, a.reference, d.name, d.createdAt)" + REPORTS;
    String REPORT_ORDER = " order by d.createdAt desc, d.id asc";
    @Query(value = REPORT_HEADERS + REPORT_ORDER, countQuery = "select count(d)" + REPORTS)
    Page<DashboardEntryDto> findIssuedReports(Pageable bounds);
    @Query(value = REPORT_HEADERS + " and " + PORTFOLIO + REPORT_ORDER,
            countQuery = "select count(d)" + REPORTS + " and " + PORTFOLIO)
    Page<DashboardEntryDto> findIssuedPortfolioReports(String portfolioId, Pageable bounds);
    @Query(value = REPORT_HEADERS + " and " + STAFF + REPORT_ORDER,
            countQuery = "select count(d)" + REPORTS + " and " + STAFF)
    Page<DashboardEntryDto> findIssuedAssignedReports(String username, String division, Set<String> roles, Pageable bounds);

    @EntityGraph(attributePaths = "portfolio")
    Page<AssignmentEntity> findAllByOrderByUpdatedAtDescIdAsc(Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    Page<AssignmentEntity> findByStatusOrderByUpdatedAtDescIdAsc(String status, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    Page<AssignmentEntity> findByPortfolioIdOrderByUpdatedAtDescIdAsc(String portfolioId, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    Page<AssignmentEntity> findByPortfolioIdAndStatusOrderByUpdatedAtDescIdAsc(String portfolioId, String status, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + TEXT + ORDER, countQuery = COUNT + TEXT)
    Page<AssignmentEntity> findByRegisterText(String text, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + STATUS + " and " + TEXT + ORDER, countQuery = COUNT + STATUS + " and " + TEXT)
    Page<AssignmentEntity> findByStatusAndRegisterText(String status, String text, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + PORTFOLIO + " and " + TEXT + ORDER, countQuery = COUNT + PORTFOLIO + " and " + TEXT)
    Page<AssignmentEntity> findByPortfolioAndRegisterText(String portfolioId, String text, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + PORTFOLIO + " and " + STATUS + " and " + TEXT + ORDER,
           countQuery = COUNT + PORTFOLIO + " and " + STATUS + " and " + TEXT)
    Page<AssignmentEntity> findByPortfolioAndStatusAndRegisterText(String portfolioId, String status, String text, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + STAFF + ORDER, countQuery = COUNT + STAFF)
    Page<AssignmentEntity> findAssigned(String username, String division, Set<String> roles, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + STAFF + " and " + STATUS + ORDER, countQuery = COUNT + STAFF + " and " + STATUS)
    Page<AssignmentEntity> findAssignedByStatus(String username, String division, Set<String> roles, String status, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + STAFF + " and " + TEXT + ORDER, countQuery = COUNT + STAFF + " and " + TEXT)
    Page<AssignmentEntity> findAssignedByRegisterText(String username, String division, Set<String> roles, String text, Pageable page);

    @EntityGraph(attributePaths = "portfolio")
    @Query(value = SELECT + STAFF + " and " + STATUS + " and " + TEXT + ORDER,
           countQuery = COUNT + STAFF + " and " + STATUS + " and " + TEXT)
    Page<AssignmentEntity> findAssignedByStatusAndRegisterText(String username, String division, Set<String> roles,
            String status, String text, Pageable page);
}
