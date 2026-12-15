package com.calinfo.naoaudit.identity;

import com.calinfo.naoaudit.common.Dto;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

/** Attribution complète envoyée par UserPermissionForm. La révision protège les éditions simultanées. */
@Getter
@Setter
public class UserPermissionDto implements Dto {
    private Set<String> roles;
    private String division;
    private String organisation;
    private Long revision;
}
