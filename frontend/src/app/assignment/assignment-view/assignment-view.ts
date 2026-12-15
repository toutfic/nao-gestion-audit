import { Component, effect, inject, input, signal } from '@angular/core';
import { CatalogueDto } from '../../catalogue';
import { Feedback, messages, label, date, time } from '../../shared';
import { AssignmentResource, EventDto } from '../service/assignment.model';
import { AssignmentService } from '../service/assignment.service';
import { Operation, OperationForm } from '../operation-form/operation-form';

/**
 * Charge la mission désignée par WorkspaceView et présente les actions autorisées par AssignmentController.read.
 * Les onglets partagent cette fiche ; OperationForm.completed la renouvelle après une écriture.
 */
@Component({
  selector: 'nao-assignment',
  imports: [OperationForm],
  templateUrl: './assignment-view.html',
  styleUrl: './assignment-view.css',
})
export class AssignmentView {
  readonly id = input.required<string>();
  readonly initialTab = input('overview');
  readonly catalogue = input.required<CatalogueDto>();
  readonly item = signal<AssignmentResource | null>(null);
  readonly operation = signal<Operation | null>(null);
  readonly failed = signal(false);
  readonly tab = signal('overview');
  readonly api = inject(AssignmentService);
  readonly feedback = inject(Feedback);
  get t() { return messages(); }
  readonly label = label;
  readonly date = date;
  readonly time = time;
  readonly tabs = ['overview', 'requests', 'documents', 'history'] as const;
  private sequence = 0;
  constructor() {
    effect(() => {
      const id = this.id();
      // Les files de pilotage pointent vers l'onglet de la demande ou du rapport.
      // Un favori antérieur ou un paramètre inconnu conserve l'ouverture sur la synthèse.
      const tab = this.initialTab();
      this.tab.set(tab === 'requests' || tab === 'documents' ? tab : 'overview');
      void this.load(id);
    });
  }
  async load(id: string) {
    // Un retour ou un lien profond peut désigner une autre mission avant l'arrivée de la réponse précédente.
    const seq = ++this.sequence;
    this.item.set(null);
    this.failed.set(false);
    try {
      const a = await this.api.read(id);
      if (seq === this.sequence) this.item.set(a);
    } catch (error) {
      if (seq === this.sequence) {
        this.failed.set(true);
        this.feedback.handleError(error);
      }
    }
  }
  person(id: string | null) {
    if (!id) return this.t.unassigned;
    // Une personne précédemment affectée peut être absente du catalogue actif de cette session.
    return this.catalogue().people.find((p) => p.id === id)?.name ?? id;
  }
  act(code: string, requestId?: string, documentId?: string) {
    this.operation.set({ code, requestId, documentId });
  }

  /** AssignmentServiceImpl conserve l'identifiant de version dans l'historique. Afficher son nom connu
   * et garder le motif complet, même si celui-ci contient lui aussi le séparateur du journal. */
  eventDetail(a: AssignmentResource, event: EventDto): string {
    const text = event.detail ?? '';
    if (!['SUBMIT_DOCUMENT', 'APPROVE_DOCUMENT', 'RETURN_DOCUMENT', 'ISSUE_DOCUMENT'].includes(event.action)) return text;
    const [id] = text.split(' · ', 1);
    const doc = a.documents.find(d => d.id === id);
    return doc ? doc.name + text.slice(id.length) : text;
  }
  complete(result: AssignmentResource) {
    // OperationForm.completed contient la fiche renvoyée par le serveur : toutes les pièces et les actions
    // doivent changer ensemble pour éviter de proposer dans un onglet une action devenue interdite.
    this.item.set(result);
    this.operation.set(null);
  }
  overviewActions(a: AssignmentResource) {
    // Les commandes liées à une demande ou à une pièce sont proposées dans l'onglet qui désigne leur cible.
    return a.actions.filter(
      (code) =>
        ![
          'ISSUE_DOCUMENT',
          'SUBMIT_DOCUMENT',
          'APPROVE_DOCUMENT',
          'RETURN_DOCUMENT',
          'ANSWER_REQUEST',
          'UPLOAD_EVIDENCE',
          'UPLOAD_DELIVERABLE',
          'OPEN_REQUEST',
          'CREATE_LETTER',
        ].includes(code),
    );
  }
}
