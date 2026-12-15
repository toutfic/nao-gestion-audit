package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.Dto;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Version et ordre des champs supplémentaires de réception. Dans la fiche, value contient la réponse scellée. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class ReceiptSchemaDto implements Dto {
    private Long revision;
    private List<FieldDto> fields;

    /** La clé est stable entre publications ; le libellé et les choix de chaque version restent indépendants. */
    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class FieldDto implements Dto {
        private String key, label, type;
        private boolean required, archived;
        private List<String> choices;
        private String value;
    }
}
