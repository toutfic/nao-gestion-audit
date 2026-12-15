/**
 * Keycloak traduit aussi les erreurs et les étapes supplémentaires. Après un changement dans son
 * sélecteur natif, la nouvelle page partage sa langue avec WorkspaceView sur la même origine.
 * Seule la langue est conservée. L'identité et le formulaire restent gérés par Keycloak.
 */
(() => {
  const language = document.documentElement.lang.toLowerCase().split('-')[0];
  if (language === 'en' || language === 'fr') {
    try {
      window.localStorage.setItem('nao.locale', language);
    } catch {
      // Le formulaire et son sélecteur natif fonctionnent aussi si le navigateur interdit le stockage.
    }
  }
})();
