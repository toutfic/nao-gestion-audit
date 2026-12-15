/** Fenêtre HTTP commune au registre et aux accès ; count compte toutes les lignes autorisées du filtre. */
export interface DynamicListDto<T> {
  data: T[];
  count: number;
}
