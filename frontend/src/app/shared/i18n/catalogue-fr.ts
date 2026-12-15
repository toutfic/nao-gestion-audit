import type { catalogueEnglishLabels, catalogueEnglishMessages } from './catalogue-en';

/** CatalogueView et OrganisationForm présentent ces libellés. Les noms et codes d’organismes restent ceux du portefeuille. */
export const catalogueFrenchMessages = {
  catalogueManage: 'Portefeuille des organismes',
  catalogueNew: 'Ajouter un organisme',
  catalogueEdit: 'Modifier l’organisme',
  catalogueCode: 'Code de l’organisme',
  catalogueCodeHint: 'Ce code permanent rattache les utilisateurs externes à leur organisme. Utilisez des lettres minuscules, des chiffres ou des tirets.',
  catalogueName: 'Nom de l’organisme',
  catalogueHead: 'Chef de division responsable',
  catalogueNoHead: 'Il faut un chef de division actif et rattaché à une division.',
  catalogueUnavailableHead: 'Responsable précédent',
  catalogueMinistry: 'Cet organisme est un ministère',
  catalogueSheet: 'Exiger une fiche de référence avant le classement',
  catalogueIndependentReview: 'Exiger le visa du comité de suivi pour chaque document définitif',
  catalogueReviewNotice: 'Chaque document définitif doit recevoir un visa indépendant du comité de suivi avant son émission.',
  catalogueApproved: 'Accepter de nouvelles missions',
  catalogueApprovedHint: 'Les modifications s’appliquent aux prochains dépôts. Les missions déjà ouvertes conservent le nom de l’organisme et l’affectation d’origine.',
  catalogueActive: 'Actif',
  catalogueInactive: 'Inactif',
  catalogueChanged: 'Dernière modification',
  catalogueDuplicate: 'Ce code d’organisme existe déjà. Choisissez-en un autre.',
  catalogueStale: 'Un autre administrateur a modifié cet organisme. Rechargez sa fiche avant d’appliquer vos changements.',
  catalogueReload: 'Recharger la fiche',
  catalogueInvalid: 'Vérifiez le nom et les paramètres de l’organisme.',
  catalogueInvalidCode: 'Saisissez un code permanent de 80 caractères maximum. Commencez par une lettre minuscule ou un chiffre et utilisez uniquement des lettres minuscules, des chiffres ou des tirets.',
  catalogueInvalidHead: 'Choisissez un chef de division actif et rattaché à une division.',
} as const satisfies Readonly<Record<keyof typeof catalogueEnglishMessages, string>>;

/** Le visa porte sur une version précise du document. Les codes persistés sont communs aux deux langues. */
export const catalogueFrenchLabels = {
  SUBMIT_DOCUMENT: 'Soumettre pour visa',
  APPROVE_DOCUMENT: 'Approuver le document',
  RETURN_DOCUMENT: 'Renvoyer pour correction',
  IN_REVIEW: 'En attente du visa du comité',
  ACCEPTED: 'Visa obtenu',
  NEEDS_REVISION: 'Correction demandée',
} as const satisfies Readonly<Record<keyof typeof catalogueEnglishLabels, string>>;
