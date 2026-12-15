package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.Dto;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Paramètres de la décision. L'auteur, la date et le nouvel état sont attribués par le serveur. */
@Getter @Setter
public class ActionDto implements Dto {
    private String action, text, requestId, documentId;
    /**
     * Pour ASSIGN_TEAM, OperationForm.submit() place le chef d'équipe en première position,
     * puis les auditeurs. {@link AssignmentService#act} contrôle les habilitations dans cet ordre.
     * Réordonner cette liste lors du transport changerait la responsabilité attribuée.
     */
    private List<String> personIds;
}
