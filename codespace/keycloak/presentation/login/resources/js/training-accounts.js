/**
 * Le thème de présentation charge les sept comptes fictifs auprès de la passerelle de démo.
 * Le formulaire Keycloak conserve la soumission, sa validation et la gestion des erreurs de connexion.
 */
(() => {
  'use strict';
  const roles = ['registry', 'division-head', 'team-leader', 'auditor', 'committee', 'auditee', 'admin'];
  const labels = {
    en: {
      title: 'Demo accounts', hint: 'Select an account to fill in the sign-in form.',
      openDemo: 'Select an account to open the separate demo workspace. To use this workspace, enter your own credentials.',
      account: 'Account', password: 'Password', unavailable: 'The demo accounts could not be loaded. You can still enter your credentials.',
      names: ['Registry', 'Division head', 'Team leader', 'Auditor', 'Monitoring Committee', 'Audited organisation', 'Administrator'],
    },
    fr: {
      title: 'Comptes de démonstration', hint: 'Choisissez un compte pour remplir le formulaire de connexion.',
      openDemo: 'Choisissez un compte pour ouvrir l’espace de démonstration séparé. Pour accéder à cet espace-ci, saisissez vos propres identifiants.',
      account: 'Compte', password: 'Mot de passe', unavailable: 'Les comptes de démonstration sont indisponibles. Vous pouvez saisir vos identifiants.',
      names: ['Bureau d’enregistrement', 'Chef de division', 'Chef d’équipe', 'Auditeur', 'Comité de suivi', 'Organisme audité', 'Administrateur'],
    },
  };

  /** Le lanceur réserve le port 8081 à la formation. La cible dérive exclusivement de l’origine
   * courante : les paramètres du navigateur et les comptes affichés ne peuvent pas changer d’hôte. */
  function presentationOrigin() {
    // Les cookies ignorent les ports. L’adresse de bouclage numérique sépare la démo de localhost.
    const localDemo = 'http://127.0.0.1:8081';
    if (location.origin === 'http://localhost:8080' || location.origin === localDemo) return localDemo;
    if (location.protocol !== 'https:' || location.port) return null;
    const [host, ...domain] = location.hostname.split('.');
    const dnsLabel = /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/;
    const forwarding = /^(.+)-(8080|8081)$/.exec(host);
    // Les ports privés d'un même Codespace ont le même nom et le même domaine de transfert.
    if (!forwarding || !dnsLabel.test(host) || !dnsLabel.test(forwarding[1])
        || domain.length < 2 || !domain.every(label => dnsLabel.test(label))) return null;
    return 'https://' + forwarding[1] + '-8081.' + domain.join('.');
  }

  const restartKey = 'nao.training.requested-role';

  /** Le résolveur OIDC de formation transmet le seul identifiant public dans login_hint.
   * Les écrans de nouvelle tentative gardent la saisie de l'utilisateur après une erreur. */
  function initialRole(form) {
    let pending;
    try {
      pending = sessionStorage.getItem(restartKey);
      sessionStorage.removeItem(restartKey);
    } catch { /* Le choix manuel reste disponible même sans stockage d’onglet. */ }
    if (form.querySelector('[aria-invalid="true"]')) return null;
    // « Redémarrer la connexion » conserve la transaction Keycloak mais retire login_hint de l'URL.
    // Le nom public est consommé une seule fois, exclusivement sur le formulaire qui suit.
    if (location.pathname === '/identity/realms/nao/login-actions/authenticate' && roles.includes(pending)) return pending;
    if (location.pathname !== '/identity/realms/nao/protocol/openid-connect/auth') return null;
    const hints = new URLSearchParams(location.search).getAll('login_hint');
    return hints.length === 1 && roles.includes(hints[0]) ? hints[0] : null;
  }

  /** Le contrat est volontairement fermé aux sept rôles fictifs servis par la passerelle de démonstration.
   * Une réponse d’erreur ou un fichier destiné à une autre installation ne doit pas être rendu. */
  async function loadAccounts() {
    // Le proxy privé de Codespaces exige son cookie même pour une ressource publique de la démo.
    const response = await fetch('/demo/presenter-accounts.json', {
      mode: 'same-origin', credentials: 'same-origin', redirect: 'error', cache: 'no-store',
      headers: {Accept: 'application/json'},
    });
    if (!response.ok) throw new Error('accounts-unavailable');
    const accounts = await response.json();
    if (!accounts || typeof accounts !== 'object' || Object.keys(accounts).length !== roles.length
        || !roles.every(role => typeof accounts[role] === 'string' && accounts[role].length > 0 && accounts[role].length <= 256)) {
      throw new Error('accounts-unavailable');
    }
    return accounts;
  }

  function element(tag, text) {
    const node = document.createElement(tag);
    if (text) node.textContent = text;
    return node;
  }

  function fill(input, value) {
    input.value = value;
    input.dispatchEvent(new Event('input', {bubbles: true}));
    input.dispatchEvent(new Event('change', {bubbles: true}));
  }

  async function mount() {
    const form = document.getElementById('kc-form-login');
    const username = form?.querySelector('input[name=username]');
    const password = form?.querySelector('input[name=password]');
    const restart = document.getElementById('reset-login');
    const canEnterUser = username && !username.readOnly;
    // Sur une session SSO existante, Keycloak propose d'abord le dernier utilisateur. Seule sa
    // propre action de redémarrage permet alors de choisir un compte différent.
    if (!password || (!canEnterUser && !restart) || new URL(form.action).origin !== location.origin) return;
    try {
      // Retirer la copie chiffrée laissée dans cet onglet par l’ancienne aide à l’import.
      sessionStorage.removeItem('nao.demo.presentation.v1');
    } catch { /* La liste courante fonctionne aussi lorsque le stockage est bloqué. */ }
    const target = presentationOrigin();
    if (!target) return;
    const inDemo = location.origin === target;
    const selectedRole = inDemo ? initialRole(form) : null;
    const language = document.documentElement.lang.toLowerCase().startsWith('fr') ? 'fr' : 'en';
    const copy = labels[language];
    const panel = element('section');
    panel.className = 'demo-accounts';
    const title = element('h2', copy.title);
    title.id = 'demo-accounts-title';
    panel.setAttribute('aria-labelledby', title.id);
    const hint = element('p', inDemo ? copy.hint : copy.openDemo);
    panel.append(title, hint);
    // Le panneau est extérieur au formulaire. Une action dans la liste ne peut pas envoyer d'identifiants.
    form.after(panel);
    let accounts;
    try {
      accounts = await loadAccounts();
    } catch {
      hint.textContent = copy.unavailable;
      return;
    }

    const columns = element('div');
    columns.className = 'demo-columns';
    columns.setAttribute('aria-hidden', 'true');
    columns.append(element('span', copy.account), element('span', copy.password));
    const list = element('ul');
    panel.append(columns, list);
    const submit = form.querySelector('button[type=submit],input[type=submit]');
    function prefill(role) {
      if (!canEnterUser) {
        try { sessionStorage.setItem(restartKey, role); } catch { /* Le choix sera proposé sur la page suivante. */ }
        restart.click();
        return;
      }
      fill(username, role);
      fill(password, accounts[role]);
      // Le focus ramène au formulaire sur téléphone. Un second geste explicite valide la connexion.
      submit?.focus();
    }
    for (const [index, role] of roles.entries()) {
      const row = element('li');
      const choose = element(inDemo ? 'button' : 'a');
      choose.className = 'demo-account-action';
      choose.dataset.account = role;
      if (inDemo) {
        choose.type = 'button';
        choose.onclick = () => prefill(role);
      } else {
        // Le résolveur contrôle ces paramètres. prompt=login présente le formulaire même après une autre démo.
        const url = new URL('/oauth2/authorization/nao', target);
        url.searchParams.set('login_hint', role);
        url.searchParams.set('prompt', 'login');
        url.searchParams.set('ui_locales', language);
        choose.href = url.href;
        choose.referrerPolicy = 'no-referrer';
      }
      const identity = element('span');
      identity.className = 'demo-identity';
      const name = element('strong', copy.names[index]);
      const login = element('code', role);
      identity.append(name, login);
      const secret = element('code', accounts[role]);
      secret.className = 'demo-password';
      choose.append(identity, secret);
      row.append(choose);
      list.append(row);
    }
    if (selectedRole) prefill(selectedRole);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', mount, {once: true});
  else void mount();
})();
