/** Textes du portefeuille pour le catalogue de langue anglaise utilisé par CatalogueView et OrganisationForm. */
export const catalogueEnglishMessages = {
  catalogueManage: 'Organisation portfolio',
  catalogueNew: 'Add organisation',
  catalogueEdit: 'Edit organisation',
  catalogueCode: 'Organisation code',
  catalogueCodeHint: 'A permanent code used to link external users. Use lowercase letters, numbers or hyphens.',
  catalogueName: 'Organisation name',
  catalogueHead: 'Responsible division head',
  catalogueNoHead: 'An active division head with an assigned division is required.',
  catalogueUnavailableHead: 'Previously assigned',
  catalogueMinistry: 'This organisation is a ministry',
  catalogueSheet: 'Require a reference sheet before Registry filing',
  catalogueIndependentReview: 'Require Monitoring Committee approval for each final document',
  catalogueReviewNotice: 'Each final document needs independent Monitoring Committee approval before it can be issued.',
  catalogueApproved: 'Accept new assignments',
  catalogueApprovedHint: 'Changes apply to future receipts. Existing assignment records keep their original routing and name.',
  catalogueActive: 'Active',
  catalogueInactive: 'Inactive',
  catalogueChanged: 'Last edited',
  catalogueDuplicate: 'This organisation code already exists. Choose another code.',
  catalogueStale: 'Another administrator updated this organisation. Reload its record before applying your changes.',
  catalogueReload: 'Reload record',
  catalogueInvalid: 'Check the organisation name and settings.',
  catalogueInvalidCode: 'Enter a permanent lowercase code of up to 80 characters, starting with a letter or number.',
  catalogueInvalidHead: 'Choose a current division head with an assigned division.',
} as const;

/** États et commandes du circuit de revue documentaire affichés pour la version concernée. */
export const catalogueEnglishLabels = {
  SUBMIT_DOCUMENT: 'Submit for review',
  APPROVE_DOCUMENT: 'Approve document',
  RETURN_DOCUMENT: 'Return for revision',
  IN_REVIEW: 'Awaiting committee review',
  ACCEPTED: 'Approved for issue',
  NEEDS_REVISION: 'Revision requested',
} as const;
