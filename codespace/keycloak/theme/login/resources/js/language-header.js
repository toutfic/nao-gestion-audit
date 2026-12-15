/**
 * Place le choix de langue dans le bandeau de la page de connexion. Le serveur d'identité
 * conserve les options, leurs URL de bascule et le nom accessible du contrôle pour chaque realm.
 */
(() => {
  function placeLanguageInHeader() {
    const header = document.getElementById('kc-header');
    const select = document.getElementById('login-select-toggle');
    if (!header || !select || header.contains(select)) return;

    const oldControl = select.closest('.pf-v5-c-form-control');
    const oldUtilities = oldControl?.closest('.pf-v5-c-login__main-header-utilities');
    const picker = document.createElement('span');
    picker.className = 'audit-language';
    const language = document.documentElement.lang.toLowerCase().split('-')[0];
    picker.dataset.language = language;
    const code = document.createElement('span');
    code.setAttribute('aria-hidden', 'true');
    code.textContent = language.toUpperCase();

    // Déplacer le select conserve le clavier, le menu mobile et la navigation Keycloak.
    // Le code court et son drapeau sont décoratifs, les options gardent leurs noms complets.
    picker.append(code, select);
    header.append(picker);
    oldControl?.remove();
    if (oldUtilities && !oldUtilities.childElementCount) oldUtilities.remove();
  }

  // Ce script partagé est chargé dans le head sur toutes les étapes de connexion.
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', placeLanguageInHeader, {once: true});
  } else {
    placeLanguageInHeader();
  }
})();
