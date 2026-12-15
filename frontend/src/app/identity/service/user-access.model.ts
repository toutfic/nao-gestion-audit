/** Projection JSON de UserAccessDto côté Java, commune à SessionService et à la liste administrative. */
export interface UserAccessDto {
  username: string;
  displayName: string;
  roles: string[];
  division: string | null;
  organisation: string | null;
  enabled: boolean;
  assignable: boolean;
  grantRevision: number;
}

/** État complet du formulaire, rejoué uniquement contre la révision affichée à l'administrateur. */
export interface UserPermissionDto {
  roles: string[];
  division: string | null;
  organisation: string | null;
  revision: number;
}

/** UserAccessController.update() accepte l'état local demandé ; les rôles proviennent de l'identité vérifiée. */
export interface AccessUpdateDto {
  enabled: boolean;
}
