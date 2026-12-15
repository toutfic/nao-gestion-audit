import { AfterViewInit, Component, ElementRef, inject, input, OnInit, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import type { OrganisationDto } from '../../catalogue';
import { Feedback, label, messages, messageState } from '../../shared';
import type { UserAccessDto } from '../service/user-access.model';
import { UserAccessService } from '../service/user-access.service';

/** Attribue les fonctions à une identité liée par OIDC. UserPermissionServiceImpl vérifie aussi
 * les incompatibilités externe/interne, la révision et la protection des administrateurs. */
@Component({
  selector: 'nao-user-permission-form', imports: [FormsModule],
  templateUrl: './user-permission-form.html', styleUrl: './user-permission-form.css',
})
export class UserPermissionForm implements OnInit, AfterViewInit {
  readonly profile = input.required<UserAccessDto>();
  readonly organisations = input.required<OrganisationDto[]>();
  readonly cancel = output<void>();
  readonly saved = output<void>();
  readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  readonly options = ['REGISTRY', 'DIVISION_HEAD', 'TEAM_LEADER', 'AUDITOR', 'COMMITTEE', 'AUDITEE'];
  get t() { return messages(); }
  readonly label = label;
  readonly busy = signal(false);
  readonly error = messageState();
  private readonly api = inject(UserAccessService);
  private readonly feedback = inject(Feedback);
  roles: string[] = [];
  division = '';
  organisation = '';

  ngOnInit() {
    const p = this.profile();
    this.roles = [...p.roles];
    this.division = p.division ?? '';
    this.organisation = p.organisation ?? '';
  }
  ngAfterViewInit() { this.dialog().nativeElement.showModal(); }
  get needsDivision() { return this.roles.some(r => ['DIVISION_HEAD', 'TEAM_LEADER', 'AUDITOR'].includes(r)); }

  toggle(role: string, enabled: boolean) {
    // Une identité externe a une seule fonction ; retirer ses anciens rôles évite une combinaison ambiguë.
    if (!enabled) this.roles = this.roles.filter(r => r !== role);
    else if (role === 'AUDITEE') this.roles = [role];
    else this.roles = [...this.roles.filter(r => r !== 'AUDITEE'), role];
  }
  async submit() {
    if (this.busy()) return;
    const p = this.profile();
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.api.updatePermissions(p.username, {
        roles: this.roles, division: this.needsDivision ? this.division.trim() : null,
        organisation: this.roles.includes('AUDITEE') ? this.organisation : null, revision: p.grantRevision,
      });
      this.saved.emit();
    } catch (e) {
      this.error.set(e instanceof HttpErrorResponse && e.status === 409 ? 'permissionConflict' : this.feedback.describeError(e));
    } finally {
      this.busy.set(false);
    }
  }
}
