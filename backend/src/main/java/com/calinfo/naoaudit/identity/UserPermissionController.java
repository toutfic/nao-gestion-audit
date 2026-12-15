package com.calinfo.naoaudit.identity;

import org.springframework.web.bind.annotation.*;

/** L'habilitation appartient au profil nommé ; les mots de passe et la création du sujet relèvent du SSO. */
@RestController
@RequestMapping("/api/v1/users/{username}/permissions")
class UserPermissionController {
    private final UserPermissionService permissions;
    UserPermissionController(UserPermissionService permissions) { this.permissions = permissions; }

    @PutMapping("/current")
    UserAccessDto update(@PathVariable String username, @RequestBody UserPermissionDto change) {
        return permissions.update(username, change);
    }
}
