import { Component, inject, input, OnInit, output, signal } from '@angular/core';
import { date, Feedback, initials, label, messages } from '../../shared';
import type { CatalogueDto, OrganisationResource } from '../service/catalogue.model';
import { CatalogueService } from '../service/catalogue.service';
import { OrganisationForm } from '../organisation-form/organisation-form';

/**
 * Présente les organismes et les fonctions du personnel que CatalogueController rend visibles au profil connecté.
 * WorkspaceView.init() transmet le même catalogue à cette vue et aux écrans de mission, pour que l'annuaire
 * et les choix du formulaire reflètent le même périmètre au cours de la consultation.
 */
@Component({
  selector: 'nao-directory',
  imports: [OrganisationForm],
  templateUrl: './catalogue-view.html',
  styleUrl: './catalogue-view.css',
})
export class CatalogueView implements OnInit {
  readonly catalogue = input.required<CatalogueDto>();
  /** WorkspaceView remplace le catalogue partagé après création, changement de routage ou désactivation. */
  readonly catalogueChanged = output<CatalogueDto>();
  get t() { return messages(); }
  readonly initials = initials;
  readonly label = label;
  readonly date = date;
  readonly editor = signal<OrganisationResource | 'new' | null>(null);
  readonly rows = signal<OrganisationResource[]>([]);
  readonly total = signal(0);
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly limit = 15;
  start = 0;
  private readonly api = inject(CatalogueService);
  private readonly feedback = inject(Feedback);

  ngOnInit() {
    // La liste métier inclut les organismes retirés ; un utilisateur sans capacité ne la demande jamais.
    if (this.catalogue().canManageOrganisations) void this.load(0);
  }

  async load(start: number) {
    this.busy.set(true);
    this.failed.set(false);
    try {
      const page = await this.api.listOrganisations(start, this.limit);
      this.rows.set(page.data);
      this.total.set(page.count);
      this.start = start;
    } catch (error) {
      this.failed.set(true);
      this.feedback.handleError(error);
    } finally {
      this.busy.set(false);
    }
  }

  async refresh(saved: boolean) {
    const previous = this.editor();
    this.editor.set(null);
    this.busy.set(true);
    try {
      // Une seule réponse alimente toutes les futures réceptions de l'espace de travail.
      this.catalogueChanged.emit(await this.api.read());
      await this.load(this.start);
      // Un conflit de révision rouvre la fiche serveur, même si son nouveau nom l'a déplacée sur une autre page.
      if (!saved && previous && previous !== 'new') this.editor.set(await this.api.readOrganisation(previous.id));
      if (saved && !this.failed()) this.feedback.notice('saved');
    } catch (error) {
      this.failed.set(true);
      this.feedback.handleError(error);
    } finally { this.busy.set(false); }
  }
}
