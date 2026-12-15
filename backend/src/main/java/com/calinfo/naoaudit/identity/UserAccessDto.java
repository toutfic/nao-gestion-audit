package com.calinfo.naoaudit.identity;

import com.calinfo.naoaudit.common.Dto;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/** Vue des droits pour la session ou l'annuaire ; le cycle de vie du compte appartient à Keycloak. */
@Getter
@Setter
@AllArgsConstructor
public class UserAccessDto implements Dto {
    private String username;
    private String displayName;
    private Set<String> roles;
    private String division;
    private String organisation;
    private boolean enabled;
    private boolean assignable;
    private long grantRevision;
}
