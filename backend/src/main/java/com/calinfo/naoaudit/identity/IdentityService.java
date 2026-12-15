package com.calinfo.naoaudit.identity;

import com.calinfo.naoaudit.common.DynamicListDto;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/** Lie le compte applicatif au sujet vérifié et permet au responsable des accès de le suspendre. */
public interface IdentityService extends CurrentActorService {
    void synchronise(OidcUser user);
    boolean allowed(OidcUser user);
    /** Profil courant lu par WorkspaceView avant le catalogue. Sa portée vient de la session vérifiée. */
    UserAccessDto readSession();
    DynamicListDto<UserAccessDto> list(int start, int limit);
    /** UserAccessList relit sa page après le PUT ; les sessions déjà ouvertes sont contrôlées par {@link #allowed}. */
    UserAccessDto update(String username, AccessUpdateDto request);
}
