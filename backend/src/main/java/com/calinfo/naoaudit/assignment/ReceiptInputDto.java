package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.Dto;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

/** Partie JSON du dépôt multipart : le client transmet les valeurs et la révision réellement présentée. */
@Getter @Setter
public class ReceiptInputDto implements Dto {
    private Long revision;
    private Map<String, String> values;
}
