import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Feedback, localErrorContext, messages, messageState } from '../../shared';
import { ReceiptFieldDto, ReceiptSchemaDto } from '../service/assignment.model';
import { AssignmentService } from '../service/assignment.service';

/**
 * L'administrateur édite un brouillon local puis publie l'ensemble ordonné sous une même révision.
 * ReceiptSchemaController refuse une publication dépassée ; le brouillon reste visible jusqu'au rechargement explicite.
 */
@Component({
  selector: 'nao-receipt-settings',
  imports: [FormsModule],
  templateUrl: './receipt-settings-view.html',
  styleUrl: './receipt-settings-view.css',
})
export class ReceiptSettingsView implements OnInit {
  get t() { return messages(); }
  readonly form = signal<ReceiptSchemaDto | null>(null);
  readonly busy = signal(false);
  readonly error = messageState();
  readonly dirty = signal(false);
  private readonly api = inject(AssignmentService);
  private readonly feedback = inject(Feedback);
  private savedKeys = new Set<string>();

  ngOnInit() { void this.load(); }
  async load() {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set(null);
    try {
      this.accept(await this.api.receiptSchema(localErrorContext()));
    } catch (error) {
      this.error.set(this.feedback.describeError(error));
    } finally { this.busy.set(false); }
  }
  private accept(schema: ReceiptSchemaDto) {
    this.form.set(schema);
    this.savedKeys = new Set(schema.fields.map(f => f.key));
    this.dirty.set(false);
  }
  add() {
    const schema = this.form();
    if (!schema || schema.fields.length >= 100) return;
    // Une clé opaque reste stable lors d'un changement d'intitulé, d'ordre ou de langue.
    const field: ReceiptFieldDto = { key: 'f-' + crypto.randomUUID(), label: '', type: 'TEXT',
      required: false, archived: false, choices: [] };
    this.form.set({ ...schema, fields: [...schema.fields, field] });
    this.dirty.set(true);
  }
  persisted(field: ReceiptFieldDto) { return this.savedKeys.has(field.key); }
  archiveOrRemove(field: ReceiptFieldDto) {
    const schema = this.form();
    if (!schema) return;
    // Une définition publiée est archivée : sa clé ne peut plus disparaître lors d'une publication ultérieure.
    if (this.persisted(field)) field.archived = !field.archived;
    else this.form.set({ ...schema, fields: schema.fields.filter(f => f !== field) });
    this.dirty.set(true);
  }
  move(index: number, shift: number) {
    const schema = this.form();
    if (!schema) return;
    const fields = [...schema.fields];
    fields.splice(index + shift, 0, ...fields.splice(index, 1));
    this.form.set({ ...schema, fields });
    this.dirty.set(true);
  }
  choices(field: ReceiptFieldDto, text: string) {
    field.choices = text.split('\n');
    this.dirty.set(true);
  }
  async save() {
    const schema = this.form();
    if (!schema || this.busy() || !this.dirty()) return;
    this.error.set(null);
    const fields = schema.fields.map(field => ({ ...field, label: field.label.trim(),
      choices: field.type === 'TEXT' ? [] : field.choices.map(c => c.trim()).filter(Boolean) }));
    if (fields.some(f => !f.label || (f.type === 'CHOICE' && (!f.choices.length ||
        f.choices.length > 30 || f.choices.some(c => c.length > 100) || new Set(f.choices).size !== f.choices.length)))) {
      this.error.set('receiptFieldsInvalid');
      return;
    }
    this.busy.set(true);
    try {
      this.accept(await this.api.updateReceiptSchema({ ...schema, fields }, localErrorContext()));
      this.feedback.notice('saved');
    } catch (error) {
      this.error.set(this.feedback.describeError(error));
    } finally { this.busy.set(false); }
  }
}
