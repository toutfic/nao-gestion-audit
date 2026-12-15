import type { receiptFieldMessages } from './receipt-fields.en';

/** Traduit les commandes de paramétrage. Les libellés des champs et les choix saisis par le NAO restent des données métier. */
export const receiptFieldFrenchMessages = {
  receiptFields: 'Champs du formulaire de réception',
  receiptFieldsHelp: 'Choisissez les informations à renseigner par le bureau d’enregistrement ou l’organisme audité lors du dépôt des états financiers.',
  receiptFieldsEmpty: 'Aucun champ supplémentaire configuré.',
  receiptFieldsInvalid: 'Vérifiez les libellés, les choix proposés et les réponses obligatoires.',
  receiptFieldsChanged: 'Le formulaire de réception a changé. Rechargez les champs et vérifiez vos réponses.',
  fieldLabel: 'Libellé du champ',
  fieldType: 'Type de champ',
  shortText: 'Texte court',
  choice: 'Liste de choix',
  choices: 'Choix (un par ligne)',
  requiredField: 'Obligatoire',
  optionalField: 'Facultatif',
  archivedField: 'Archivé',
  archiveField: 'Archiver le champ',
  restoreField: 'Rétablir le champ',
  removeField: 'Supprimer le brouillon',
  moveUp: 'Monter',
  moveDown: 'Descendre',
  addField: 'Ajouter un champ',
  publishFields: 'Publier les champs',
  reloadFields: 'Recharger les champs',
  revision: 'Version',
} as const satisfies Readonly<Record<keyof typeof receiptFieldMessages, string>>;
