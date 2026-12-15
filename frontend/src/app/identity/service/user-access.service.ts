import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import type { DynamicListDto } from '../../shared';
import type { AccessUpdateDto, UserAccessDto, UserPermissionDto } from './user-access.model';
import { localErrorContext } from '../../shared';

/**
 * Traduit les opérations de UserAccessList en appels à UserAccessController.list() et update().
 * start est un décalage en nombre de comptes ; le serveur fixe leur ordre et renvoie le total avant pagination.
 * Le PUT transmet l'état désiré pour que sa répétition ne puisse inverser la décision de suspension.
 */
@Injectable({ providedIn: 'root' })
export class UserAccessService {
  private readonly http = inject(HttpClient);
  private readonly path = '/api/v1/users';

  list(start: number, limit: number): Promise<DynamicListDto<UserAccessDto>> {
    return firstValueFrom(this.http.get<DynamicListDto<UserAccessDto>>(this.path, { params: { start, limit } }));
  }

  update(username: string, change: AccessUpdateDto): Promise<UserAccessDto> {
    return firstValueFrom(this.http.put<UserAccessDto>(this.path + '/' + encodeURIComponent(username), change));
  }

  /** UserPermissionForm garde le brouillon si une validation ou un conflit est renvoyé. */
  updatePermissions(username: string, change: UserPermissionDto): Promise<UserAccessDto> {
    return firstValueFrom(this.http.put<UserAccessDto>(
      this.path + '/' + encodeURIComponent(username) + '/permissions/current', change, { context: localErrorContext() }));
  }
}
