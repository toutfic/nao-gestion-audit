import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import type { DynamicListDto } from '../../shared';
import type { ReceiptInputDto, ReceiptSchemaDto } from './assignment.model';
import type { ActionDto, AssignmentResource, AssignmentSummary, DashboardDto, DashboardEntryDto, DashboardQueue } from './assignment.model';

/**
 * Client d'AssignmentController pour la liste, la fiche et les opérations de mission.
 * Le contrôleur renvoie le périmètre, les actions et le total autorisés pour la session courante.
 */
@Injectable({ providedIn: 'root' })
export class AssignmentService {
  private readonly http = inject(HttpClient);
  private readonly path = '/api/v1/assignments';
  private readonly dashboardPath = '/api/v1/dashboards/current';

  /** DashboardController.read applique le même périmètre que list, y compris lors d'un cumul de rôles. */
  dashboard() {
    return firstValueFrom(this.http.get<DashboardDto>(this.dashboardPath));
  }
  dashboardEntries(kind: DashboardQueue, start: number, limit: number) {
    return firstValueFrom(this.http.get<DynamicListDto<DashboardEntryDto>>(this.dashboardPath + '/entries', {
      params: { kind, start, limit },
    }));
  }

  list(q: string, status: string, start: number, limit: number) {
    return firstValueFrom(this.http.get<DynamicListDto<AssignmentSummary>>(this.path, { params: { q, status, start, limit } }));
  }
  read(id: string) {
    return firstValueFrom(this.http.get<AssignmentResource>(this.url(id)));
  }
  /** ReceiptSettingsView publie toute la version ordonnée ; OperationForm relit la version active à chaque nouveau dépôt. */
  receiptSchema(context?: HttpContext) {
    return firstValueFrom(this.http.get<ReceiptSchemaDto>('/api/v1/receipt-forms/current', { context }));
  }
  updateReceiptSchema(schema: ReceiptSchemaDto, context?: HttpContext) {
    return firstValueFrom(this.http.put<ReceiptSchemaDto>('/api/v1/receipt-forms/current', schema, { context }));
  }
  create(organisationId: string, period: string, file: File, receiptKey: string, context?: HttpContext, fields?: ReceiptInputDto) {
    const body = new FormData();
    body.set('organisation-id', organisationId);
    body.set('period', period);
    body.set('file', file);
    if (fields) body.set('receipt-fields', new Blob([JSON.stringify(fields)], { type: 'application/json' }));
    // OperationForm.createReceipt conserve la clé du brouillon pour qu'AssignmentServiceImpl.create reconnaisse un rejeu.
    return firstValueFrom(this.http.post<AssignmentResource>(this.path, body, { headers: { 'Idempotency-Key': receiptKey }, context }));
  }
  apply(id: string, command: ActionDto, context?: HttpContext) {
    // AssignmentController.act reçoit le JSON dans l'ordre établi par OperationForm, notamment pour personIds.
    return firstValueFrom(this.http.post<AssignmentResource>(this.url(id) + '/actions', command, { context }));
  }
  upload(id: string, kind: string, file: File, requestId?: string, documentId?: string, context?: HttpContext) {
    const body = new FormData();
    body.set('kind', kind);
    body.set('file', file);
    if (requestId) body.set('request-id', requestId);
    if (documentId) body.set('document-id', documentId);
    return firstValueFrom(this.http.post<AssignmentResource>(this.url(id) + '/documents', body, { context }));
  }
  content(id: string, document: string): string {
    // Le téléchargement natif utilise la session de même origine ; AssignmentController.download vérifie le parent.
    return this.url(id) + '/documents/' + encodeURIComponent(document);
  }
  /** Téléchargement natif : le navigateur écrit le ZIP sur disque sans le matérialiser dans un Blob Angular. */
  registryPackage(id: string): string {
    return this.url(id) + '/registry-packages/current';
  }
  private url(id: string) {
    return this.path + '/' + encodeURIComponent(id);
  }
}
