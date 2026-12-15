package com.calinfo.naoaudit.identity;

import com.calinfo.naoaudit.common.DynamicListDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SessionService.current() lit le profil OIDC pour que WorkspaceView.init() puisse ouvrir la session
 * ou présenter le refus. UserAccessList passe par le client Angular UserAccessService pour les
 * lectures paginées et les suspensions. {@link IdentityService#update} protège aussi les appels
 * directs indépendamment des boutons affichés.
 */
@RestController
@RequestMapping("/api/v1/users")
class UserAccessController {
    private final IdentityService identity;

    UserAccessController(IdentityService identity) {
        this.identity = identity;
    }

    @GetMapping("/current")
    UserAccessDto current() {
        return identity.readSession();
    }

    @GetMapping
    DynamicListDto<UserAccessDto> list(@RequestParam(defaultValue = "0") int start,
                                       @RequestParam(defaultValue = "50") int limit) {
        return identity.list(start, limit);
    }

    @PutMapping("/{username}")
    UserAccessDto update(@PathVariable String username, @RequestBody AccessUpdateDto request) {
        return identity.update(username, request);
    }
}
