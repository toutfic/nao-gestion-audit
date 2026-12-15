package com.calinfo.naoaudit.catalogue;

import com.calinfo.naoaudit.common.Resource;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Fiche administrative du portefeuille. Le code stable rattache missions et identités externes.
 * La division est déduite du chef sélectionné. Révision, auteur et date proviennent du serveur. */
@Getter @Setter
public class OrganisationResource implements Resource<String> {
    private String id, name, division, divisionHead, changedBy;
    private Boolean approved, ministry, referenceRequired;
    /** Fige sur chaque nouvelle mission l'obligation d'un avis du comité par version de livrable. */
    private Boolean reviewRequired;
    private Long revision;
    private Instant changedAt;
}
