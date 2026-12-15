import { AfterViewInit, Component, ElementRef, inject, input, OnInit, output, signal, viewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Feedback, messages, messageState } from '../../shared';
import { CatalogueService } from '../service/catalogue.service';
import type { OrganisationInput, OrganisationResource, PersonDto } from '../service/catalogue.model';

/** Édite une copie locale. CatalogueView relit les deux périmètres après saved et republie le catalogue
 * aux formulaires de réception. Le serveur lie la division au chef et contrôle à nouveau l'habilitation. */
@Component({
  selector: 'nao-organisation-form',
  imports: [FormsModule],
  templateUrl: './organisation-form.html',
  styleUrl: './organisation-form.css',
})
export class OrganisationForm implements OnInit, AfterViewInit {
  readonly source = input.required<OrganisationResource | null>();
  readonly heads = input.required<PersonDto[]>();
  readonly cancel = output<void>();
  readonly saved = output<void>();
  readonly reload = output<void>();
  get t() { return messages(); }
  readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  readonly busy = signal(false);
  readonly error = messageState();
  readonly stale = signal(false);
  private readonly feedback = inject(Feedback);
  private readonly api = inject(CatalogueService);
  form: OrganisationInput = { id: '', name: '', divisionHead: '', approved: true, ministry: false, referenceRequired: false, reviewRequired: false, revision: null };

  ngOnInit() {
    const row = this.source();
    if (row) {
      const { id, name, divisionHead, approved, ministry, referenceRequired, reviewRequired, revision } = row;
      this.form = { id, name, divisionHead, approved, ministry, referenceRequired, reviewRequired, revision };
    }
  }

  ngAfterViewInit() { this.dialog().nativeElement.showModal(); }

  hasHead(id: string): boolean {
    return this.heads().some(p => p.id === id);
  }

  dismiss(event?: Event) {
    event?.preventDefault();
    if (!this.busy()) this.cancel.emit();
  }

  async submit() {
    if (this.busy() || this.stale()) return;
    this.busy.set(true);
    this.error.set(null);
    try {
      // L'ancien chef peut rester inscrit lors d'une désactivation ; aucune nouvelle réception ne l'utilisera.
      const data = { ...this.form, name: this.form.name.trim(), referenceRequired: this.form.ministry && this.form.referenceRequired };
      if (this.source()) await this.api.update(data);
      else await this.api.create(data);
      this.saved.emit();
    } catch (error) {
      const code = error instanceof HttpErrorResponse ? error.error?.code : '';
      this.stale.set(code === 'catalogue.stale' || code === 'catalogue.missing');
      this.error.set(this.feedback.describeError(error));
    } finally { this.busy.set(false); }
  }
}
