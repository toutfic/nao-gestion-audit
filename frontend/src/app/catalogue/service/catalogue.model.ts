/** Entrée du portefeuille approuvé. Le catalogue Java masque le chef de division pour un organisme externe. */
export interface OrganisationDto {
  id: string;
  name: string;
  division: string;
  ministry: boolean;
  referenceRequired: boolean;
  divisionHead: string | null;
}

/** Une ligne par fonction. L'identité peut être dépourvue de division ; OperationForm compare la division de la mission pour proposer ses membres. */
export interface PersonDto {
  id: string;
  name: string;
  role: string;
  division: string | null;
}

/**
 * Réponse du catalogue courant utilisé par CatalogueView et les écrans du domaine assignment.
 * canReceive permet de proposer le formulaire de réception ; les autorisations sont revérifiées au dépôt.
 */
export interface CatalogueDto {
  organisations: OrganisationDto[];
  people: PersonDto[];
  canReceive: boolean;
  canManageOrganisations: boolean;
  managementHeads: PersonDto[];
}

/** La révision provient de la dernière lecture du gestionnaire. Le serveur dérive lui-même la division et l'auteur. */
export interface OrganisationResource {
  id: string;
  name: string;
  division: string;
  divisionHead: string;
  ministry: boolean;
  referenceRequired: boolean;
  approved: boolean;
  reviewRequired: boolean;
  revision: number;
  changedAt: string | null;
  changedBy: string | null;
}

/** Un nouveau code ne porte pas encore de révision. L'administrateur choisit le responsable, dont le profil fixe la division. */
export type OrganisationInput = Pick<OrganisationResource, 'id' | 'name' | 'divisionHead' | 'ministry' | 'referenceRequired' | 'reviewRequired' | 'approved'> & { revision: number | null };
