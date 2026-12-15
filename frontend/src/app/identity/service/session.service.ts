import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { localErrorContext } from '../../shared';
import type { UserAccessDto } from './user-access.model';

/**
 * Découvre l'utilisateur de la session auprès de UserAccessController.current() et ferme sa session applicative.
 * Spring assure l'échange OIDC avec Keycloak. Le client utilise les cookies de la même origine.
 */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly http = inject(HttpClient);
  async current(): Promise<UserAccessDto | null> {
    try {
      return await firstValueFrom(
        this.http.get<UserAccessDto>('/api/v1/users/current', { context: localErrorContext() }),
      );
    } catch (error) {
      // Un 401 au démarrage est le chemin normal vers la connexion. WorkspaceView.init() traite un 403 comme un refus.
      if (error instanceof HttpErrorResponse && error.status === 401) return null;
      throw error;
    }
  }
  async logout(): Promise<void> {
    // La requête de même origine transmet le jeton CSRF. SecurityConfig renvoie la destination OIDC
    // issue de la configuration du serveur afin que l'onglet puisse aussi fermer la session sur le domaine d'identité.
    const destination = await firstValueFrom(this.http.post('/logout', null, {
      headers: { Accept: 'text/uri-list' }, responseType: 'text',
    }));
    window.location.replace(destination);
  }
}
