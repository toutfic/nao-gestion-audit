import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { DynamicListDto, Feedback, date, label, messages, phrase } from '../../shared';
import { AssignmentSummary, DashboardDto, DashboardEntryDto, DashboardQueue, assignmentStages } from '../service/assignment.model';
import { AssignmentService } from '../service/assignment.service';

/**
 * Point d'entrée du pilotage. DashboardController calcule étapes et files sur les missions visibles
 * par la session. Les liens d'étape rouvrent AssignmentList.initialStage ; les pièces et demandes
 * rejoignent AssignmentView.initialTab, où les permissions de la mission sont à nouveau contrôlées.
 */
@Component({
  selector: 'nao-assignment-dashboard',
  templateUrl: './assignment-dashboard-view.html',
  styleUrl: './assignment-dashboard-view.css',
})
export class AssignmentDashboardView implements OnInit {
  /** WorkspaceView fournit la même capacité que le registre et garde la responsabilité d'ouvrir OperationForm. */
  readonly canReceive = input(false);
  readonly create = output<void>();
  get t() { return messages(); }
  readonly date = date;
  readonly label = label;
  readonly stages = assignmentStages;
  readonly snapshot = signal<DashboardDto | null>(null);
  readonly recent = signal<AssignmentSummary[]>([]);
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly queue = signal<DashboardQueue>('open-requests');
  readonly queuePage = signal<DynamicListDto<DashboardEntryDto>>({ data: [], count: 0 });
  readonly queueBusy = signal(false);
  readonly queueOffset = signal(0);
  readonly limit = 5;
  readonly total = computed(() => Object.values(this.snapshot()?.stages ?? {}).reduce((sum, count) => sum + count, 0));
  private readonly api = inject(AssignmentService);
  private readonly feedback = inject(Feedback);
  private queueSequence = 0;

  ngOnInit() { void this.refresh(); }

  async refresh() {
    if (this.busy()) return;
    this.busy.set(true);
    this.failed.set(false);
    // Une page demandée avant le rafraîchissement appartient à la photographie précédente.
    ++this.queueSequence;
    this.queueBusy.set(false);
    try {
      const [snapshot, recent] = await Promise.all([this.api.dashboard(), this.api.list('', '', 0, this.limit)]);
      this.snapshot.set(snapshot);
      this.recent.set(recent.data);
      this.select(this.queue());
    } catch (error) {
      this.failed.set(true);
      this.feedback.handleError(error);
    } finally {
      this.busy.set(false);
    }
  }

  select(queue: DashboardQueue) {
    const snapshot = this.snapshot();
    if (!snapshot) return;
    // Les deux premières pages et leurs totaux viennent de la même lecture du DashboardController.
    ++this.queueSequence;
    this.queue.set(queue);
    this.queueBusy.set(false);
    this.queueOffset.set(0);
    this.queuePage.set(queue === 'open-requests' ? snapshot.openRequests : snapshot.issuedReports);
  }

  async move(start: number) {
    const sequence = ++this.queueSequence;
    this.queueBusy.set(true);
    try {
      const page = await this.api.dashboardEntries(this.queue(), start, this.limit);
      // Changer de file pendant la pagination rend obsolète le résultat de la file précédente.
      if (sequence === this.queueSequence) {
        if (!page.data.length && start > 0) {
          // Des réponses concurrentes peuvent avoir supprimé la dernière page des demandes ouvertes.
          await this.refresh();
        } else {
          this.queueOffset.set(start);
          this.queuePage.set(page);
        }
      }
    } catch (error) {
      if (sequence === this.queueSequence) this.feedback.handleError(error);
    } finally {
      if (sequence === this.queueSequence) this.queueBusy.set(false);
    }
  }

  range(): string {
    return phrase(this.t.range, {
      first: this.queueOffset() + 1, last: this.queueOffset() + this.queuePage().data.length, total: this.queuePage().count,
    });
  }
}
