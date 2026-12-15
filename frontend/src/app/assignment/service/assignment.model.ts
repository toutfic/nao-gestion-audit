import type { DynamicListDto } from '../../shared';

/** Ordre du circuit suivi par le registre et par les liens de pilotage ; un statut absent du bilan compte zéro. */
export const assignmentStages = ['RECEIVED', 'PLANNING', 'AWAITING_APPROVAL', 'IN_PROGRESS', 'REPORTING', 'FILED', 'CLOSED'] as const;

/** Champs de la réponse d'AssignmentController.list utilisés pour le registre et son export CSV. */
export interface AssignmentSummary {
  id: string;
  reference: string;
  organisationId: string;
  organisation: string;
  division: string;
  period: string;
  status: string;
  divisionHead: string | null;
  teamLeader: string | null;
  auditors: string[];
  updatedAt: string;
  ministry: boolean;
  referenceRequired: boolean;
}
export interface RequestDto {
  id: string;
  question: string;
  answer: string | null;
  status: string;
  createdAt: string;
  answeredAt: string | null;
}
export interface DocumentDto {
  id: string;
  name: string;
  kind: string;
  requestId: string | null;
  state: string;
  /** Décision d'AssignmentPolicy pour cette version, distincte de l'ensemble des commandes du dossier. */
  actions: string[];
  createdAt: string;
}
export interface EventDto {
  action: string;
  actor: string;
  at: string;
  detail: string | null;
}
/** Fiche de référence renvoyée par AssignmentController après lecture ou mutation, avec les actions encore permises. */
export interface AssignmentResource extends AssignmentSummary {
  reviewRequired: boolean;
  receiptFields?: ReceiptSchemaDto | null;
  plan: string | null;
  registryReference: string | null;
  /** Autorisation de lecture du ZIP Registry calculée par le serveur pour cette mission classée. */
  registryPackageAvailable: boolean;
  requests: RequestDto[];
  documents: DocumentDto[];
  history: EventDto[];
  actions: string[];
}
/** Commande JSON lue par AssignmentController.act ; les dépôts de fichiers ont leur propre contrat multipart. */
export interface ActionDto {
  action: string;
  text?: string;
  /** Pour ASSIGN_TEAM, OperationForm.submit place le chef en tête, position contrôlée par AssignmentServiceImpl.assignTeam. */
  personIds?: string[];
  requestId?: string;
  documentId?: string;
}

/** Chaque ligne désigne une demande ou un rapport réel ; le lien ouvre son onglet dans la mission. */
export interface DashboardEntryDto {
  id: string;
  assignmentId: string;
  reference: string;
  title: string;
  createdAt: string;
}

export type DashboardQueue = 'open-requests' | 'issued-reports';

/** Les champs suivent l'ordre de publication. value n'est renseigné que dans le formulaire figé sur une mission. */
export interface ReceiptFieldDto {
  key: string;
  label: string;
  type: 'TEXT' | 'CHOICE';
  required: boolean;
  archived: boolean;
  choices: string[];
  value?: string | null;
}
export interface ReceiptSchemaDto {
  revision: number;
  fields: ReceiptFieldDto[];
}
export interface ReceiptInputDto {
  revision: number;
  values: Record<string, string>;
}

/** DashboardController.read fournit une photographie cohérente des étapes et de la première page des deux files. */
export interface DashboardDto {
  stages: Record<string, number>;
  openRequests: DynamicListDto<DashboardEntryDto>;
  issuedReports: DynamicListDto<DashboardEntryDto>;
}
