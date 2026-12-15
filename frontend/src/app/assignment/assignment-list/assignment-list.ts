import { Component, OnChanges, inject, input, output, signal, SimpleChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CatalogueDto } from '../../catalogue';
import { DynamicListDto, Feedback, date, messages, initials, label, language, phrase } from '../../shared';
import { AssignmentSummary, assignmentStages } from '../service/assignment.model';
import { AssignmentService } from '../service/assignment.service';

const optionalColumns = ['period', 'division', 'stage', 'leader', 'updated'] as const;
type Column = typeof optionalColumns[number];

/**
 * Présente les missions autorisées par AssignmentController.list et exporte la même sélection.
 * WorkspaceView fournit le catalogue de la session et ouvre OperationForm quand la liste émet create.
 */
@Component({
  selector: 'nao-register',
  imports: [FormsModule],
  templateUrl: './assignment-list.html',
  styleUrl: './assignment-list.css',
})
export class AssignmentList implements OnChanges {
  readonly catalogue = input.required<CatalogueDto>();
  readonly initialStage = input('');
  readonly create = output<void>();
  get t() { return messages(); }
  readonly label = label;
  readonly date = date;
  readonly phrase = phrase;
  readonly stages = assignmentStages;
  readonly initials = initials;
  readonly columns = optionalColumns;
  readonly visible = signal<ReadonlySet<Column>>(this.readColumns());
  readonly page = signal<DynamicListDto<AssignmentSummary>>({ data: [], count: 0 });
  readonly busy = signal(true);
  readonly exporting = signal(false);
  readonly failed = signal(false);
  readonly limit = 10;
  offset = 0;
  query = '';
  stage = '';
  appliedQuery = '';
  appliedStage = '';
  private sequence = 0;
  private readonly api = inject(AssignmentService);
  private readonly feedback = inject(Feedback);

  /** Cette préférence d'affichage ne contient que des noms de colonnes. Aucune mission ni identité
   * n'est conservée sur l'appareil. Les réponses et l'export restent bornés par les droits serveur. */
  private readColumns(): ReadonlySet<Column> {
    const defaults: Column[] = ['period', 'stage', 'leader', 'updated'];
    try {
      const values: unknown = JSON.parse(localStorage.getItem('nao.register.columns.v1') ?? 'null');
      return new Set(Array.isArray(values) ? optionalColumns.filter(key => values.includes(key)) : defaults);
    } catch {
      return new Set(defaults);
    }
  }
  toggleColumn(column: Column, show: boolean) {
    const next = new Set(this.visible());
    if (show) next.add(column); else next.delete(column);
    this.visible.set(next);
    try {
      localStorage.setItem('nao.register.columns.v1', JSON.stringify([...next]));
    } catch {
      // La préférence reste utilisable dans cette vue si le navigateur interdit le stockage local.
    }
  }

  ngOnChanges(changes: SimpleChanges) {
    // Un autre lien du tableau peut viser la même instance de registre. Un simple rechargement du
    // catalogue de session doit en revanche laisser en place la recherche et la page déjà consultées.
    if (changes['initialStage'] || changes['catalogue']?.firstChange) {
      this.stage = this.stages.find((s) => s === this.initialStage()) ?? '';
      this.query = '';
      this.filter();
    }
  }
  filter() {
    // La page et le CSV gardent la même sélection si l'utilisateur modifie le texte sans valider le filtre.
    this.appliedQuery = this.query.trim();
    this.appliedStage = this.stage;
    void this.load(0);
  }
  clear() {
    this.query = '';
    this.stage = '';
    this.filter();
  }
  async load(offset: number) {
    // Un changement rapide de page ou de filtre peut inverser l'ordre des réponses du serveur.
    const token = ++this.sequence;
    this.busy.set(true);
    this.failed.set(false);
    try {
      const result = await this.api.list(this.appliedQuery, this.appliedStage, offset, this.limit);
      if (token === this.sequence) {
        this.offset = offset;
        this.page.set(result);
      }
    } catch (error) {
      if (token === this.sequence) {
        this.failed.set(true);
        this.feedback.handleError(error);
      }
    } finally {
      if (token === this.sequence) this.busy.set(false);
    }
  }
  person(id: string) {
    return this.catalogue().people.find((p) => p.id === id)?.name ?? id;
  }
  range() {
    return phrase(this.t.range, {
      first: this.offset + 1,
      last: this.offset + this.page().data.length,
      total: this.page().count,
    });
  }
  async exportCsv() {
    if (this.exporting()) return;
    this.exporting.set(true);
    const q = this.appliedQuery,
      stage = this.appliedStage;
    try {
      // Un export paginé conserve la langue choisie au clic pour ses en-têtes et toutes ses lignes.
      const locale = language(), titles = this.t;
      const rows: string[][] = [
        [titles.reference, titles.organisation, titles.period, titles.division, titles.stage, titles.leader, titles.updated],
      ];
      const ids = new Set<string>();
      let start = 0,
        total: number | undefined;
      do {
        const batch = await this.api.list(q, stage, start, 100);
        // Les lots sont lus séparément. Un total qui change ou une page manquante rendrait le fichier trompeur.
        if ((total !== undefined && total !== batch.count) || (start < batch.count && !batch.data.length)) {
          this.feedback.notice('exportFailure', true);
          return;
        }
        total = batch.count;
        for (const item of batch.data) {
          // Une mission déplacée entre deux lots peut réapparaître même lorsque le total n'a pas changé.
          if (ids.has(item.id)) {
            this.feedback.notice('exportFailure', true);
            return;
          }
          ids.add(item.id);
          rows.push([
            item.reference,
            item.organisation,
            item.period,
            item.division,
            label(item.status, locale),
            item.teamLeader ? this.person(item.teamLeader) : '',
            item.updatedAt,
          ]);
        }
        start += batch.data.length;
      } while (start < total);
      // Les cellules importées dans un tableur ne doivent pas interpréter de formule fournie par un organisme.
      const cell = (s: string) =>
        '"' + (/^[\s]*[=+@-]|^[\t\r\n]/.test(s) ? "'" : '') + s.replaceAll('"', '""') + '"';
      const blob = new Blob(['\uFEFF', rows.map((row) => row.map(cell).join(',')).join('\r\n')], {
        type: 'text/csv;charset=utf-8',
      });
      const href = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = href;
      a.download = titles.exportFilename;
      a.click();
      setTimeout(() => URL.revokeObjectURL(href), 1000);
    } catch (error) {
      this.feedback.handleError(error);
    } finally {
      this.exporting.set(false);
    }
  }
}
