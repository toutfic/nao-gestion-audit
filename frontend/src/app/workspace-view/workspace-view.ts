import { Component, HostListener, OnInit, effect, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { AssignmentDashboardView, AssignmentList, AssignmentResource, AssignmentView, OperationForm, ReceiptSettingsView } from '../assignment';
import { CatalogueDto, CatalogueService, CatalogueView } from '../catalogue';
import { SessionService, UserAccessDto, UserAccessList } from '../identity';
import { Feedback, LanguageSelector, language, initials, label, messages } from '../shared';

type Screen = 'dashboard' | 'register' | 'assignment' | 'directory' | 'access' | 'settings';

/** L'accueil et les favoris enregistrés avant le renommage convergent vers les liens affichés par la navigation. */
const bookmarkRoutes = new Map([
  ['', 'dashboards'],
  ['register', 'assignments'],
  ['directory', 'catalogues'],
  ['access', 'users'],
]);

/**
 * Coordonne les écrans de mission, de catalogue et d'identité. SessionService.current() fournit
 * le profil connecté. CatalogueService.read() fournit ensuite le même périmètre à l'annuaire et
 * aux formulaires. AssignmentView charge séparément la mission désignée par le fragment.
 */
@Component({
  selector: 'nao-workspace',
  imports: [AssignmentDashboardView, AssignmentView, AssignmentList, OperationForm, ReceiptSettingsView, UserAccessList, CatalogueView, LanguageSelector],
  templateUrl: './workspace-view.html',
  styleUrl: './workspace-view.css',
})
export class WorkspaceView implements OnInit {
  get t() { return messages(); }
  readonly language = language;
  readonly initials = initials;
  readonly label = label;
  readonly feedback = inject(Feedback);
  readonly user = signal<UserAccessDto | null>(null);
  readonly catalogue = signal<CatalogueDto | null>(null);
  readonly loading = signal(true);
  readonly failed = signal(false);
  readonly denied = signal(false);
  readonly offline = signal(!navigator.onLine);
  readonly screen = signal<Screen>('register');
  readonly selected = signal('');
  readonly registerStage = signal('');
  readonly assignmentTab = signal('overview');
  readonly create = signal(false);
  private readonly session = inject(SessionService);
  private readonly portfolios = inject(CatalogueService);

  constructor() {
    effect(() => {
      if (this.feedback.expired()) {
        // Après expiration signalée par Feedback, masquer aussi les données et le formulaire de l'ancienne session.
        this.user.set(null);
        this.catalogue.set(null);
        this.create.set(false);
      }
    });
  }
  ngOnInit() {
    this.navigate();
    void this.init();
  }
  async init() {
    this.loading.set(true);
    this.failed.set(false);
    this.denied.set(false);
    try {
      const user = await this.session.current();
      this.user.set(user);
      // Une visite anonyme affiche l'entrée OIDC. Le catalogue dépend des droits du profil authentifié.
      if (user) this.catalogue.set(await this.portfolios.read());
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status === 403) {
        // Le compte est connu mais interdit : proposer la déconnexion plutôt qu'une nouvelle tentative de chargement.
        this.denied.set(true);
        this.user.set(null);
        this.catalogue.set(null);
      } else {
        this.failed.set(true);
        this.feedback.handleError(e);
      }
    } finally {
      this.loading.set(false);
    }
  }
  @HostListener('window:hashchange') navigate() {
    const [path, query = ''] = location.hash.replace(/^#\/?/, '').split('?', 2);
    const params = new URLSearchParams(query);
    const canonical = bookmarkRoutes.get(path);
    // Remplacer l'entrée en place garde le bouton Précédent sur la page visitée avant l'ancien favori.
    if (canonical) history.replaceState(history.state, '', '#/' + canonical + (query ? '?' + query : ''));
    const [collection, id] = (canonical ?? path).split('/');
    // Les liens du tableau de bord gardent leur étape ou leur onglet quand on recharge ou partage le favori.
    this.registerStage.set(params.get('status') ?? '');
    this.assignmentTab.set(params.get('tab') ?? 'overview');
    this.create.set(false);
    if (collection === 'assignments' && id) {
      this.selected.set(id);
      this.screen.set('assignment');
    } else {
      this.screen.set(collection === 'catalogues' ? 'directory' : collection === 'users' ? 'access' : collection === 'settings' ? 'settings'
        : collection === 'dashboards' ? 'dashboard' : 'register');
    }
    window.scrollTo(0, 0);
  }
  @HostListener('window:offline') lostNetwork() {
    this.offline.set(true);
  }
  @HostListener('window:online') regainedNetwork() {
    this.offline.set(false);
  }
  async logout() {
    try {
      await this.session.logout();
    } catch (error) {
      this.feedback.handleError(error);
    }
  }
  created(item: AssignmentResource) {
    // Pour une réception, OperationForm.completed porte l'identifiant attribué par le serveur.
    // AssignmentView relit cette mission via le lien profond que l'agent peut ensuite conserver.
    this.create.set(false);
    location.hash = '/assignments/' + encodeURIComponent(item.id);
  }
}
