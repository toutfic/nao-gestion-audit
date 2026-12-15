package com.calinfo.naoaudit.identity;

/** Confie les droits métier d'une identité déjà vérifiée à l'administrateur applicatif. */
public interface UserPermissionService {
    UserAccessDto update(String username, UserPermissionDto request);
}
