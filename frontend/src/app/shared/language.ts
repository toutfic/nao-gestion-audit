import { computed, signal } from '@angular/core';
import { englishLabels, englishMessages } from './i18n/en';
import { frenchLabels, frenchMessages } from './i18n/fr';

export type Language = 'en' | 'fr';
export type MessageKey = keyof typeof englishMessages;
type Parameters = Readonly<Record<string, string | number | boolean | null>>;
export type Message = MessageKey | { key: MessageKey; values: Parameters };
const storageKey = 'nao.locale';
const catalogues = { en: englishMessages, fr: frenchMessages };
const labels: Record<Language, Readonly<Record<string, string>>> = { en: englishLabels, fr: frenchLabels };

function supported(value: string | null): value is Language {
  return value === 'en' || value === 'fr';
}

/** Keycloak et Angular se partagent seulement cette préférence de langue sur l'origine de l'application. */
function preferred(): Language {
  try {
    const saved = localStorage.getItem(storageKey);
    if (supported(saved)) return saved;
  } catch {
    // Une politique de confidentialité peut bloquer le stockage tout en autorisant les deux interfaces.
  }
  return navigator.languages.map(value => value.toLowerCase().split('-')[0]).find(supported) ?? 'en';
}
const active = signal<Language>(preferred());
export const language = active.asReadonly();
export const messages = computed(() => catalogues[language()]);

function apply(selected: Language) {
  active.set(selected);
  document.documentElement.lang = selected;
  document.title = catalogues[selected].dashboardTitle;
}

/** Appelée par main avant le bootstrap, pour traduire aussi le titre et une éventuelle erreur de démarrage. */
export function initialiseLanguage() {
  apply(language());
  window.addEventListener('storage', event => {
    if (event.key === storageKey && supported(event.newValue)) apply(event.newValue);
  });
  window.addEventListener('pageshow', event => {
    // Un retour depuis l’écran d’identité peut restaurer Angular depuis le cache de navigation.
    if (event.persisted) apply(preferred());
  });
}

/** Le signal invalide uniquement le rendu. Aucune navigation ni recréation des formulaires en cours. */
export function chooseLanguage(value: string) {
  if (!supported(value)) return;
  apply(value);
  try {
    localStorage.setItem(storageKey, value);
  } catch {
    // Le choix s'applique à la page et au lien OIDC même si ce navigateur refuse de le mémoriser.
  }
}

/** Présente un code métier inconnu comme donnée lisible, sans traduire le texte libre des utilisateurs. */
export function label(code: string, locale: Language = language()): string {
  return labels[locale][code] ?? code.toLowerCase().replaceAll('_', ' ');
}
export function phrase(pattern: string, values: Parameters): string {
  return pattern.replace(/\{(\w+)\}/g, (_, name: string) => String(values[name] ?? ''));
}

/** Feedback et les dialogues conservent la clé et ses arguments. Le texte déjà affiché suit ainsi
 * un changement de langue, sans déclencher une nouvelle validation ou répéter la requête HTTP. */
export function messageState() {
  const content = signal<Message | null>(null);
  const text = computed(() => {
    const item = content();
    if (!item) return '';
    return typeof item === 'string' ? messages()[item] : phrase(messages()[item.key], item.values);
  });
  return { text, set: content.set };
}

/** Les deux présentations emploient la même heure de Maurice, quel que soit le fuseau du poste. */
function formatters(options: Intl.DateTimeFormatOptions) {
  const settings = { ...options, timeZone: 'Indian/Mauritius' };
  return { en: new Intl.DateTimeFormat('en-GB', settings), fr: new Intl.DateTimeFormat('fr-FR', settings) };
}
const dates = formatters({ day: '2-digit', month: 'short', year: 'numeric' });
const times = formatters({ hour: '2-digit', minute: '2-digit', second: '2-digit' });
export function date(value: string): string {
  return value ? dates[language()].format(new Date(value)) : '—';
}
export function time(value: string): string {
  return value ? times[language()].format(new Date(value)) : '—';
}
export function initials(name: string): string {
  return name.trim().split(/\s+/).slice(0, 2).map(word => word[0]).join('').toUpperCase();
}
