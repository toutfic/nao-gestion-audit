import { Component, OnInit, input, inject, signal } from '@angular/core';
import type { UserAccessDto } from '../service/user-access.model';
import { UserAccessService } from '../service/user-access.service';
import { Feedback, initials, messages, label, phrase } from '../../shared';
import type { OrganisationDto } from '../../catalogue';
import { UserPermissionForm } from '../user-permission-form/user-permission-form';

/**
 * Présente à l'administrateur la liste paginée des comptes et permet d'en suspendre ou rétablir l'accès local.
 * WorkspaceView fournit le profil actif pour identifier les comptes protégés dans l'interface.
 * UserAccessController délègue les contrôles d'habilitation et de protection à IdentityService.update().
 */
@Component({
  selector: 'nao-access',
  imports: [UserPermissionForm],
  templateUrl: './user-access-list.html',
  styleUrl: './user-access-list.css',
})
export class UserAccessList implements OnInit {
  readonly user = input.required<UserAccessDto>();
  readonly organisations = input.required<OrganisationDto[]>();
  readonly editing = signal<UserAccessDto | null>(null);
  readonly pending = signal<UserAccessDto | null>(null);
  get t() { return messages(); }
  readonly label = label;
  readonly initials = initials;
  readonly phrase = phrase;
  readonly data = signal<UserAccessDto[]>([]);
  readonly count = signal(0);
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly changing = signal('');
  readonly limit = 15;
  start = 0;
  private readonly api = inject(UserAccessService);
  private readonly feedback = inject(Feedback);
  ngOnInit() {
    void this.load(0);
  }
  async load(start: number) {
    this.busy.set(true);
    this.failed.set(false);
    try {
      const result = await this.api.list(start, this.limit);
      // Le total couvre tout l'annuaire autorisé et commande la pagination même si le dernier lot est incomplet.
      this.data.set(result.data);
      this.count.set(result.count);
      this.start = start;
    } catch (e) {
      this.failed.set(true);
      this.feedback.handleError(e);
    } finally {
      this.busy.set(false);
    }
  }
  /** L'identité cible reste stable si l'administrateur change la langue de la confirmation. */
  ask(profile: UserAccessDto, dialog: HTMLDialogElement) {
    if (this.changing() || dialog.open) return;
    this.pending.set(profile);
    dialog.showModal();
  }
  async change(dialog: HTMLDialogElement) {
    const profile = this.pending();
    if (!profile || this.changing() || !dialog.open) return;
    // Seule cette action confirme l'écriture. Fermer avec Échap ou Annuler ne modifie aucun accès.
    dialog.close();
    this.changing.set(profile.username);
    try {
      await this.api.update(profile.username, { enabled: !profile.enabled });
      // Relire le lot courant après le PUT pour présenter aussi les changements des autres administrateurs.
      await this.load(this.start);
      if (!this.failed()) this.feedback.notice('saved');
    } catch (e) {
      this.feedback.handleError(e);
    } finally {
      this.changing.set('');
    }
  }

  /** Après écriture ou annulation, relire les révisions avant qu'un autre formulaire soit ouvert. */
  async closePermissions(saved: boolean) {
    this.editing.set(null);
    await this.load(this.start);
    if (saved && !this.failed()) this.feedback.notice('saved');
  }
}
