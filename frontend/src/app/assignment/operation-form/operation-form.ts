import { AfterViewInit, Component, ElementRef, inject, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { CatalogueDto } from '../../catalogue';
import { Feedback, label, messages, messageState, localErrorContext, type MessageKey } from '../../shared';
import { ActionDto, AssignmentResource, ReceiptSchemaDto } from '../service/assignment.model';
import { AssignmentService } from '../service/assignment.service';

/** Paramètres locaux fournis par AssignmentView.act ou par WorkspaceView à l'ouverture d'une réception. */
export interface Operation {
  code: string;
  requestId?: string;
  documentId?: string;
}

const accept = '.pdf,.txt,.csv,.xlsx,.docx,.png,.jpg,.jpeg';
const limits: Record<string, number> = {
  SAVE_PLAN: 16000,
  RETURN_PLAN: 400,
  RETURN_DOCUMENT: 400,
  OPEN_REQUEST: 4000,
  ANSWER_REQUEST: 8000,
  CREATE_LETTER: 16000,
};
const textFields: Partial<Record<string, MessageKey>> = {
  SAVE_PLAN: 'plan',
  RETURN_PLAN: 'reason',
  RETURN_DOCUMENT: 'reason',
  OPEN_REQUEST: 'question',
  ANSWER_REQUEST: 'answer',
  CREATE_LETTER: 'letter',
};

/**
 * Recueille le brouillon d'une réception ou d'une opération proposée par AssignmentView.
 * AssignmentController fait revérifier la portée et l'état au moment de l'écriture ;
 * le parent reçoit par completed la fiche résultante, ou retrouve sa vue précédente après cancel.
 */
@Component({
  selector: 'nao-operation',
  imports: [FormsModule],
  templateUrl: './operation-form.html',
  styleUrl: './operation-form.css',
})
export class OperationForm implements AfterViewInit {
  readonly operation = input.required<Operation>();
  readonly catalogue = input.required<CatalogueDto>();
  readonly assignment = input<AssignmentResource | null>(null);
  readonly cancel = output<void>();
  readonly completed = output<AssignmentResource>();
  readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  readonly busy = signal(false);
  readonly error = messageState();
  get t() { return messages(); }
  readonly label = label;
  readonly accept = accept;
  readonly textFields = textFields;
  readonly limits = limits;
  readonly receiptSchema = signal<ReceiptSchemaDto | null>(null);
  readonly fieldsLoading = signal(false);
  readonly fieldsStale = signal(false);
  receiptValues: Record<string, string> = {};
  private readonly api = inject(AssignmentService);
  private readonly feedback = inject(Feedback);
  organisationId = '';
  period = '';
  leader = '';
  auditors: string[] = [];
  text = '';
  documentName = '';
  kind = 'AUDIT_REPORT';
  requestId = '';
  file: File | null = null;
  private receiptAttempt?: { period: string; organisation: string; file: File; fields: string; key: string };

  /** Une republication pendant la saisie conserve seulement les réponses aux clés toujours actives. */
  async loadFields() {
    this.fieldsLoading.set(true);
    this.error.set(null);
    try {
      const schema = await this.api.receiptSchema(localErrorContext());
      const active = schema.fields.filter(f => !f.archived);
      this.receiptValues = Object.fromEntries(active.map(f => [f.key, this.receiptValues[f.key] ?? '']));
      this.receiptSchema.set({ ...schema, fields: active });
      this.fieldsStale.set(false);
    } catch (error) {
      this.receiptSchema.set(null);
      this.error.set(this.feedback.describeError(error));
    } finally { this.fieldsLoading.set(false); }
  }

  /** Une nouvelle tentative réseau du même dépôt garde sa clé. Une modification du brouillon ouvre une réception distincte. */
  private createReceipt(file: File): Promise<AssignmentResource> {
    const period = this.period.trim();
    const fields = { revision: this.receiptSchema()!.revision, values: this.receiptValues };
    // La révision fait partie du brouillon : le serveur vérifie un rejeu sur l'instantané effectivement reçu.
    const formSignature = JSON.stringify(fields);
    if (!this.receiptAttempt || this.receiptAttempt.file !== file || this.receiptAttempt.fields !== formSignature ||
        this.receiptAttempt.period !== period || this.receiptAttempt.organisation !== this.organisationId) {
      this.receiptAttempt = { period, organisation: this.organisationId, file, fields: formSignature, key: crypto.randomUUID() };
    }
    return this.api.create(this.organisationId, period, file, this.receiptAttempt.key, localErrorContext(), fields);
  }

  ngAfterViewInit() {
    this.dialog().nativeElement.showModal();
  }
  ngOnInit() {
    const a = this.assignment(),
      op = this.operation();
    if (op.code === 'REGISTER_STATEMENT') void this.loadFields();
    if (a && op.code === 'ASSIGN_TEAM') {
      this.leader = a.teamLeader ?? '';
      this.auditors = [...a.auditors];
    }
    if (a && op.code === 'SAVE_PLAN') this.text = a.plan ?? '';
    if (op.documentId) {
      // Un réviseur peut avoir plusieurs versions ouvertes dans le même dossier. La confirmation nomme sa cible.
      const document = a?.documents.find((d) => d.id === op.documentId);
      this.kind = document?.kind ?? this.kind;
      this.documentName = document?.name ?? '';
    }
    this.requestId = op.requestId ?? '';
    if (this.catalogue().organisations.length === 1)
      this.organisationId = this.catalogue().organisations[0].id;
  }
  people(role: string) {
    // Le catalogue limite les choix proposés. AssignmentServiceImpl.assignTeam recontrôle l'éligibilité
    // dans la division à l'écriture, car une affectation peut changer pendant la saisie.
    return this.catalogue().people.filter(
      (p) => p.role === role && p.division === this.assignment()?.division,
    );
  }
  selectFile(event: Event) {
    this.file = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.error.set(null);
  }
  toggle(id: string, checked: boolean) {
    this.auditors = checked ? [...this.auditors, id] : this.auditors.filter((v) => v !== id);
  }
  dismiss(event?: Event) {
    event?.preventDefault();
    // Garder le dialogue ouvert jusqu'à la réponse évite de perdre le brouillon d'un dépôt en cours.
    if (!this.busy()) this.cancel.emit();
  }
  async submit() {
    if (this.busy()) return;
    this.error.set(null);
    const op = this.operation(),
      a = this.assignment();
    const receipt = op.code === 'REGISTER_STATEMENT',
      upload = ['UPLOAD_EVIDENCE', 'UPLOAD_DELIVERABLE'].includes(op.code);
    if (receipt) {
      const schema = this.receiptSchema();
      if (!schema || this.fieldsLoading() || this.fieldsStale()) return;
      if (schema.fields.some(f => (f.required && !this.receiptValues[f.key]?.trim()) ||
            (f.type === 'CHOICE' && !!this.receiptValues[f.key] && !f.choices.includes(this.receiptValues[f.key])))) {
        this.error.set('receiptFieldsInvalid');
        return;
      }
    }
    if ((receipt || upload) && !this.file) {
      this.error.set('fileRequired');
      return;
    }
    // Ces limites reproduisent celles d'AuditUpload.read pour signaler immédiatement un dépôt invalide.
    // Le serveur vérifie aussi la taille réelle du flux indépendamment des métadonnées du navigateur.
    if (
      this.file &&
      (this.file.size === 0 ||
        this.file.size > 10 * 1024 * 1024 ||
        !/\.(pdf|txt|csv|xlsx|docx|png|jpe?g)$/i.test(this.file.name))
    ) {
      this.error.set('invalidFile');
      return;
    }
    if (
      (receipt && (!this.organisationId || !this.period.trim())) ||
      (textFields[op.code] && !this.text.trim())
    ) {
      this.error.set('inputRequired');
      return;
    }
    if (op.code === 'ASSIGN_TEAM' && (!this.leader || !this.auditors.length)) {
      this.error.set('invalidPeople');
      return;
    }
    this.busy.set(true);
    try {
      let result: AssignmentResource;
      if (receipt && this.file)
        result = await this.createReceipt(this.file);
      else if (upload && a && this.file)
        result = await this.api.upload(
          a.id,
          op.code === 'UPLOAD_EVIDENCE' ? 'EVIDENCE' : this.kind,
          this.file,
          this.requestId || undefined,
          op.documentId,
          localErrorContext(),
        );
      else if (a) {
        const command: ActionDto = { action: op.code };
        if (textFields[op.code]) command.text = this.text.trim();
        if (op.code === 'ASSIGN_TEAM') {
          // AssignmentServiceImpl.assignTeam interprète le premier membre de ActionDto.personIds
          // comme chef et les suivants comme auditeurs. Trier ici pourrait attribuer le rôle à la mauvaise personne.
          command.personIds = [this.leader, ...this.auditors];
        }
        if (op.requestId) command.requestId = op.requestId;
        if (op.documentId) command.documentId = op.documentId;
        result = await this.api.apply(a.id, command, localErrorContext());
      } else return;
      this.feedback.notice(receipt ? 'successReceipt' : 'saved');
      // AssignmentView.complete remplace tous ses onglets avec cette fiche et ses nouveaux droits.
      // Pour une réception, WorkspaceView.created utilise l'identifiant effectivement attribué par le serveur.
      this.completed.emit(result);
    } catch (error) {
      // L'erreur de cette requête appartient au dialogue ; une notification concurrente reste intacte.
      if (receipt && error instanceof HttpErrorResponse && error.error?.code === 'audit.receipt.schema.changed') {
        this.fieldsStale.set(true);
      }
      this.error.set(this.feedback.describeError(error));
    } finally {
      this.busy.set(false);
    }
  }
}
