package com.calinfo.naoaudit.catalogue.impl;

import com.calinfo.naoaudit.catalogue.CatalogueDto;
import com.calinfo.naoaudit.catalogue.CatalogueService;
import com.calinfo.naoaudit.catalogue.PortfolioEntity;
import com.calinfo.naoaudit.catalogue.PortfolioReadRepository;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.CurrentActorService;
import com.calinfo.naoaudit.identity.IdentityProfileReadRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assemble l'annuaire du portefeuille et des fonctions issues des profils actifs. Le portefeuille
 * et le personnel ont des règles de visibilité distinctes, même pour une personne cumulant des rôles.
 */
@Slf4j
@Service
class CatalogueServiceImpl implements CatalogueService {
    private static final Set<String> TEAM_ROLES = Set.of("TEAM_LEADER", "AUDITOR", "DIVISION_HEAD");

    private final CurrentActorService identities;
    private final PortfolioReadRepository portfolios;
    private final PortfolioWriteRepository reservations;
    private final IdentityProfileReadRepository profiles;

    CatalogueServiceImpl(CurrentActorService identities, PortfolioReadRepository portfolios,
                         PortfolioWriteRepository reservations, IdentityProfileReadRepository profiles) {
        this.identities = identities;
        this.portfolios = portfolios;
        this.reservations = reservations;
        this.profiles = profiles;
    }

    @Override
    @Transactional(readOnly = true)
    public CatalogueDto read() {
        var actor = identities.current();
        var roles = actor.roles();
        boolean external = actor.isAuditee();
        List<PortfolioEntity> selected;
        String scope;
        // Un organisme ne peut pas élargir sa consultation au moyen d'un second rôle interne.
        if (external) {
            scope = "ORGANISATION";
            selected = actor.organisation() == null ? List.of() : portfolios.findByApprovedTrueAndId(actor.organisation());
        } else if (!actor.hasOfficeWideRole() && !Collections.disjoint(roles, TEAM_ROLES)) {
            scope = "DIVISION";
            selected = actor.division() == null ? List.of()
                    : portfolios.findByApprovedTrueAndDivisionOrderByNameAscIdAsc(actor.division());
        } else {
            scope = "REGISTRE";
            selected = portfolios.findByApprovedTrueOrderByNameAscIdAsc();
        }
        var organisations = selected.stream().map(p -> new CatalogueDto.OrganisationDto(p.getId(), p.getName(),
                p.getDivision(), external ? null : p.getDivisionHead(), p.isMinistry(), p.isReferenceRequired())).toList();
        var people = eligiblePeople(actor);
        boolean canReceive = actor.canReceiveStatements();
        log.debug("Catalogue préparé [portefeuilles={}, organismePrésent={}, divisionPrésente={}, "
                        + "organismesRendus={}, fonctionsRendues={}, réceptionPermise={}]",
                scope, actor.organisation() != null, actor.division() != null, organisations.size(), people.size(), canReceive);
        List<CatalogueDto.PersonDto> heads = List.of();
        if (actor.canManageOrganisations()) {
            // Un administrateur également chef garde sa portée opérationnelle dans people, et peut néanmoins
            // rattacher un organisme à toute division dans le formulaire d'administration.
            heads = roles.contains("DIVISION_HEAD") ? profiles.findByEnabledTrueOrderByDisplayNameAscUsernameAsc().stream()
                    .filter(p -> p.eligibleInternalRoles().contains("DIVISION_HEAD") && p.getDivision() != null)
                    .map(p -> new CatalogueDto.PersonDto(p.getUsername(), p.getDisplayName(), "DIVISION_HEAD", p.getDivision())).toList()
                    : people.stream().filter(p -> "DIVISION_HEAD".equals(p.getRole()) && p.getDivision() != null).toList();
        }
        return new CatalogueDto(organisations, people, canReceive, actor.canManageOrganisations(), heads);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CatalogueDto.PersonDto> eligiblePeople(AuditActor actor) {
        boolean head = actor.roles().contains("DIVISION_HEAD");
        // Un chef ne reçoit que son personnel, y compris si un autre rôle lui ouvre tout le portefeuille.
        if (actor.isAuditee() || (head && actor.division() == null)) {
            log.debug("Fonctions du catalogue masquées [externe={}, chefDivision={}, divisionPrésente={}]",
                    actor.isAuditee(), head, actor.division() != null);
            return List.of();
        }
        var staff = head ? profiles.findByEnabledTrueAndDivisionOrderByDisplayNameAscUsernameAsc(actor.division())
                : profiles.findByEnabledTrueOrderByDisplayNameAscUsernameAsc();
        List<CatalogueDto.PersonDto> people = new ArrayList<>();
        // Un profil actif peut occuper plusieurs fonctions ; ne pas dédupliquer uniquement par identifiant.
        for (var person : staff) {
            for (String role : person.eligibleInternalRoles()) {
                if (TEAM_ROLES.contains(role)) {
                    people.add(new CatalogueDto.PersonDto(person.getUsername(), person.getDisplayName(), role, person.getDivision()));
                }
            }
        }
        log.debug("Fonctions du catalogue préparées [personnel={}, fonctionsRendues={}]",
                head ? "DIVISION" : "PERSONNEL_ACTIF", people.size());
        return people;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PortfolioEntity> lockApprovedPortfolio(String organisationId) {
        // Une transaction autonome ici libérerait la ligne avant le contrôle de la clé de rejeu de la mission.
        return reservations.findByIdAndApprovedTrue(organisationId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PortfolioEntity> lockPortfolio(String organisationId) {
        return reservations.findById(organisationId);
    }
}
