import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { localErrorContext, type DynamicListDto } from '../../shared';
import type { CatalogueDto, OrganisationInput, OrganisationResource } from './catalogue.model';

/**
 * Client de CatalogueController.read(), qui délègue au CatalogueService Java le choix du portefeuille
 * et des fonctions accessibles dans la session active.
 * WorkspaceView.init() attend la réponse de SessionService.current() avant de charger ce catalogue.
 * Le serveur déduit le périmètre de l'identité authentifiée ; aucun identifiant de division n'est transmis.
 */
@Injectable({ providedIn: 'root' })
export class CatalogueService {
  private readonly http = inject(HttpClient);

  read(): Promise<CatalogueDto> {
    return firstValueFrom(this.http.get<CatalogueDto>('/api/v1/catalogues/current'));
  }

  /** OrganisationController.list réserve également les entrées désactivées au seul gestionnaire. */
  listOrganisations(start: number, limit: number): Promise<DynamicListDto<OrganisationResource>> {
    return firstValueFrom(this.http.get<DynamicListDto<OrganisationResource>>('/api/v1/organisations', { params: { start, limit } }));
  }

  readOrganisation(id: string): Promise<OrganisationResource> {
    return firstValueFrom(this.http.get<OrganisationResource>('/api/v1/organisations/' + encodeURIComponent(id)));
  }

  /** OrganisationForm traite les conflits dans le dialogue pour préserver le brouillon. */
  create(input: OrganisationInput): Promise<OrganisationResource> {
    return firstValueFrom(this.http.post<OrganisationResource>('/api/v1/organisations', input, { context: localErrorContext() }));
  }

  update(input: OrganisationInput): Promise<OrganisationResource> {
    return firstValueFrom(this.http.put<OrganisationResource>('/api/v1/organisations/' + encodeURIComponent(input.id), input,
      { context: localErrorContext() }));
  }
}
