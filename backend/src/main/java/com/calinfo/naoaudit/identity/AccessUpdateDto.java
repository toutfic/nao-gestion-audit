package com.calinfo.naoaudit.identity;

import com.calinfo.naoaudit.common.Dto;
import lombok.Getter;
import lombok.Setter;

/** Une valeur absente est distincte d'une demande explicite de suspension. */
@Getter
@Setter
public class AccessUpdateDto implements Dto {
    private Boolean enabled;
}
