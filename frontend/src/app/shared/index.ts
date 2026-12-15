/** Services techniques publics utilisés par plusieurs domaines de l'interface. */
export { Feedback, feedbackInterceptor, localErrorContext } from './feedback';
export { messages, language, initialiseLanguage, messageState, label, date, time, initials, phrase } from './language';
export type { MessageKey } from './language';
export { LanguageSelector } from './language-selector/language-selector';
export type { DynamicListDto } from './page';
