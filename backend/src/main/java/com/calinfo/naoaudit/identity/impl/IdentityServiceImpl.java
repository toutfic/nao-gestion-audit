package com.calinfo.naoaudit.identity.impl;

import com.calinfo.naoaudit.common.DynamicListDto;
import com.calinfo.naoaudit.common.PaginationFactory;
import com.calinfo.naoaudit.common.exception.ExceptionDiagnostic;
import com.calinfo.naoaudit.common.exception.ExceptionOriginResolver;
import com.calinfo.naoaudit.common.exception.ExceptionReportRegistry;
import com.calinfo.naoaudit.identity.AccessChangeEntity;
import com.calinfo.naoaudit.identity.AccessUpdateDto;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.IdentityProfileReadRepository;
import com.calinfo.naoaudit.identity.IdentityService;
import com.calinfo.naoaudit.identity.IdentityValidationException;
import com.calinfo.naoaudit.identity.UserAccessDto;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.server.ResponseStatusException;

/**
 * Keycloak atteste les rôles et les périmètres. L'application lie le nom au sujet stable du realm
 * et conserve la décision de suspension indépendamment des connexions ultérieures.
 * Les traces décrivent les comparaisons et les états, sans recopier le profil ni les claims.
 */
@Slf4j
@Service
class IdentityServiceImpl implements IdentityService {
    private static final Set<String> ROLES = Set.of("ADMIN", "REGISTRY", "DIVISION_HEAD", "TEAM_LEADER",
            "AUDITOR", "COMMITTEE", "AUDITEE", "WORKSPACE_MEMBER");

    private final IdentityProfileReadRepository profiles;
    private final IdentityProfileWriteRepository profileWrites;
    private final AccessChangeWriteRepository accessChanges;
    private final PaginationFactory pagination;
    private final TransactionOperations bindingTransaction;
    private final ExceptionReportRegistry reports;
    private final IdentityProfileConverter converter = new IdentityProfileConverter();

    IdentityServiceImpl(PaginationFactory pagination, IdentityProfileReadRepository profiles, IdentityProfileWriteRepository profileWrites,
                        AccessChangeWriteRepository accessChanges, PlatformTransactionManager transactions,
                        ExceptionReportRegistry reports) {
        this.profiles = profiles;
        this.pagination = pagination;
        this.profileWrites = profileWrites;
        this.accessChanges = accessChanges;
        this.reports = reports;
        var binding = new TransactionTemplate(transactions);
        binding.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.bindingTransaction = binding;
    }

    @Override
    public void synchronise(OidcUser user) {
        AuditActor actor = actor(user);
        String subject = user.getSubject();
        try {
            bindingTransaction.executeWithoutResult(status -> {
                profileWrites.reserve(actor.username(), actor.displayName());
                bindExistingProfile(subject, actor);
            });
        } catch (DataIntegrityViolationException failure) {
            // H2 traduit le ON CONFLICT en MERGE ; deux premières connexions peuvent produire une
            // violation d'unicité. La transaction perdante est déjà annulée. Ne reprendre que si
            // la ligne du même nom existe effectivement et appliquer à nouveau le contrôle du sujet.
            if (!(failure.getMostSpecificCause() instanceof SQLException sql) || !"23505".equals(sql.getSQLState())) {
                throw failure;
            }
            log.debug("Synchronisation du profil : reprise en transaction distincte [motif=unicité]");
            if (!Boolean.TRUE.equals(bindingTransaction.execute(status -> bindExistingProfile(subject, actor)))) {
                log.debug("Synchronisation du profil : reprise abandonnée [motif=profil-absent]");
                throw failure;
            }
            // Une violation d'unicité peut inclure la valeur de la clé et la requête SQL.
            // Le succès de la reprise est visible en WARN ; ses piles expurgées restent en DEBUG.
            if ((log.isWarnEnabled() || log.isDebugEnabled()) && reports.isUnreported(failure)) {
                String origin = ExceptionOriginResolver.resolve(failure);
                String message = "Réservation concurrente du profil récupérée [exceptionOrigin={}]";
                if (log.isDebugEnabled()) {
                    log.debug(message, origin, ExceptionDiagnostic.withoutMessages(failure));
                }
                log.warn(message, origin);
            }
        }
    }

    private boolean bindExistingProfile(String subject, AuditActor actor) {
        var locked = profileWrites.findByUsername(actor.username());
        if (locked.isEmpty()) {
            log.debug("Liaison du profil ignorée [motif=profil-absent]");
            return false;
        }
        var target = locked.get();
        // Un compte Keycloak recréé peut reprendre le nom, mais seul le sujet déjà lié peut réutiliser le profil.
        String boundSubject = target.getSubjectId();
        if (boundSubject == null || boundSubject.equals(subject)) {
            converter.copyClaims(subject, actor, target);
            log.debug("Liaison du profil préparée [branche={}]", boundSubject == null ? "première-liaison" : "actualisation");
        } else {
            log.debug("Liaison du profil préservée [motif=sujet-différent]");
        }
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean allowed(OidcUser user) {
        AuditActor actor = actor(user);
        if (actor.roles().isEmpty()) return refuseSession("aucun-rôle-reconnu");
        // Vérification à chaque requête pour appliquer aussi aux anciennes sessions une suspension ou un changement de portée.
        var found = profiles.findById(actor.username());
        if (found.isEmpty()) return refuseSession("profil-absent");
        var profile = found.get();
        if (!profile.isEnabled()) return refuseSession("profil-suspendu");
        if (!user.getSubject().equals(profile.getSubjectId())) return refuseSession("sujet-différent");
        if (profile.isManagedAccess()) {
            // Pour une habilitation locale, le sujet et son inscription au même périmètre signé
            // restent obligatoires. current() relit l'attribution, y compris pour une session déjà ouverte.
            if (!converter.sameSource(actor, profile) || profile.getRoles().isEmpty()) return refuseSession("habilitation-inactive");
            log.debug("Session autorisée [motif=habilitation-locale-vérifiée]");
            return true;
        }
        var effective = IdentityProfileConverter.businessRoles(actor.roles());
        if (effective.isEmpty() || !effective.equals(profile.getRoles())) return refuseSession("rôles-différents");
        if (!Objects.equals(actor.division(), profile.getDivision())) return refuseSession("division-différente");
        if (!Objects.equals(actor.organisation(), profile.getOrganisation())) return refuseSession("organisme-différent");
        log.debug("Session autorisée [motif=profil-actif-et-concordant]");
        return true;
    }

    /** Le motif fixe désigne le premier écart détecté. Aucun attribut supplémentaire n'est lu pour le diagnostic. */
    private static boolean refuseSession(String reason) {
        log.debug("Session refusée [motif={}]", reason);
        return false;
    }

    @Override
    public AuditActor current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof OidcUser user)) {
            log.debug("Lecture de session refusée [motif=identité-oidc-absente]");
            throw new AccessDeniedException("identity.required");
        }
        var signed = actor(user);
        var profile = profiles.findById(signed.username()).orElseThrow(() -> new AccessDeniedException("identity.forbidden"));
        if (!profile.isEnabled() || !user.getSubject().equals(profile.getSubjectId())) {
            throw new AccessDeniedException("identity.forbidden");
        }
        // Le filtre et le service peuvent encadrer deux transactions différentes. Une promotion
        // intervenue entre les deux ne doit jamais transmettre à un ancien jeton les nouveaux droits du realm.
        boolean agrees = profile.isManagedAccess() ? converter.sameSource(signed, profile)
                : IdentityProfileConverter.businessRoles(signed.roles()).equals(profile.getRoles())
                    && Objects.equals(signed.division(), profile.getDivision())
                    && Objects.equals(signed.organisation(), profile.getOrganisation());
        if (!agrees || profile.getRoles().isEmpty()) throw new AccessDeniedException("identity.forbidden");
        return new AuditActor(signed.username(), signed.displayName(), profile.getRoles(),
                profile.getDivision(), profile.getOrganisation());
    }

    @Override
    public UserAccessDto readSession() {
        return converter.toSessionDto(current());
    }

    /** Les rôles supplémentaires du realm n'accordent aucun droit applicatif. */
    private static AuditActor actor(OidcUser user) {
        var token = user.getIdToken();
        List<String> supplied = token.getClaimAsStringList("roles");
        Set<String> roles = new TreeSet<>(supplied == null ? List.of() : supplied);
        if (roles.retainAll(ROLES)) {
            log.debug("Rôles hors application ignorés [nombreDeRôlesRetenus={}]", roles.size());
        }
        String username = token.getPreferredUsername();
        if (username == null || username.isBlank()) {
            log.debug("Lecture de l'identité refusée [motif=nom-de-connexion-absent]");
            throw new AccessDeniedException("identity.username.required");
        }
        String name = token.getFullName();
        return new AuditActor(username, name == null || name.isBlank() ? username : name, roles,
                token.getClaimAsString("division"), token.getClaimAsString("organisation"));
    }

    private AuditActor administrator() {
        AuditActor actor = current();
        if (actor.isAuditee() || !actor.roles().contains("ADMIN")) {
            log.debug("Administration des accès refusée [motif=habilitation-absente]");
            throw new AccessDeniedException("identity.admin.required");
        }
        return actor;
    }

    /** Le lot et son total décrivent le même état de l'annuaire, dans l'ordre fixe du repository. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DynamicListDto<UserAccessDto> list(int start, int limit) {
        administrator();
        if (start < 0 || limit < 1 || limit > 100) {
            log.debug("Lecture de l'annuaire refusée [décalage={}, tailleDemandée={}, tailleAutorisée=1..100]", start, limit);
            throw new IdentityValidationException("identity.pagination.invalid");
        }
        var page = profiles.findAllByOrderByUsernameAsc(pagination.fromOffset(start, limit)).map(converter::toDto);
        var entries = page.getContent();
        long total = page.getTotalElements();
        log.debug("Lecture de l'annuaire autorisée [décalage={}, tailleDemandée={}, tailleDuLot={}, total={}]",
                start, limit, entries.size(), total);
        return new DynamicListDto<>(entries, total);
    }

    @Override
    @Transactional
    public UserAccessDto update(String username, AccessUpdateDto request) {
        AuditActor admin = administrator();
        if (request.getEnabled() == null) {
            log.debug("Modification de l'accès refusée [motif=état-absent]");
            throw new IdentityValidationException("identity.enabled.required");
        }
        var target = profileWrites.findByUsername(username)
                .orElseThrow(() -> {
                    log.debug("Modification de l'accès refusée [motif=profil-absent]");
                    return new ResponseStatusException(HttpStatus.NOT_FOUND);
                });
        if (target.getRoles().contains("ADMIN") || username.equals(admin.username())) {
            log.debug("Modification de l'accès refusée [motif=profil-protégé]");
            throw new AccessDeniedException("identity.admin.protected");
        }
        // Le verrou empêche deux suspensions simultanées d'inscrire deux décisions pour le même état.
        boolean enabled = request.getEnabled();
        boolean previous = target.isEnabled();
        if (previous != enabled) {
            target.setEnabled(enabled);
            accessChanges.save(new AccessChangeEntity(admin.username(), username, enabled));
            log.debug("Modification de l'accès préparée [actifAvant={}, actifDemandé={}]", previous, enabled);
        } else {
            log.debug("Modification de l'accès ignorée [motif=état-identique, actif={}]", previous);
        }
        return converter.toDto(target);
    }
}
