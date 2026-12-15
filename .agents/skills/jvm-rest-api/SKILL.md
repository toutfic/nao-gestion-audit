---
name: jvm-rest-api
description: >-
  Définir ou modifier les URL de contrôleurs Spring Java/Kotlin, leur version,
  le mapping de classe, le segment exposed des contrats externes, les verbes et
  statuts HTTP, les routes de composantes ou de ressources autonomes, ou une
  liste paginée DynamicListDto avec start/limit et filtres de relation.
---

# URL et listes d'API Java/Kotlin

Lire le [pattern HTTP et pagination](../../../docs/development/patterns/jvm-rest-api.md)
et les [responsabilités contrôleur/service](../../../docs/development/patterns/jvm-services.md).
Appliquer les [stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md)
avant de qualifier un objet Resource ou Dto.

## Concevoir le contrat

1. Examiner les routes, la version et les conventions déjà publiées. Choisir
   des noms anglais, en minuscules avec tirets. Toujours mettre chaque nom
   de ressource au pluriel, même pour un seul objet, à chaque niveau du
   chemin. Conserver par exemple `/contacts/{id}` et `/users/current`.
   Préférer /api/v1 ; la variante ?version=1 doit réellement router la version.
   Préserver la casse des valeurs et identifiants opaques. Ne pas lancer une
   migration générale des anciennes routes hors du changement demandé.
   Identifier le client. Le front de l'application reste interne, même documenté.
   Réserver `Api` et le segment `exposed` aux contrats publiés pour des tiers
   hors de notre contrôle. Exemple externe `/api/v1/exposed/contacts`.
   Déclarer la collection une fois avec `@RequestMapping` sur la classe.
   Garder les chemins de méthode relatifs, par exemple `/{id}` pour read.
   Justifier toute exception à ce placement.
2. Déterminer le cycle de vie métier. Une composante reste accessible via son
   parent pour tous les verbes ; une Resource autonome dispose de ses propres
   routes. Le service contrôle l'appartenance au parent et les droits. Pour une
   relation plusieurs-à-plusieurs, réutiliser list avec des filtres typés.
3. Appliquer GET/read ou list, POST/create, PUT/update, DELETE/delete et les
   statuts du pattern. Une création rend 201 ; une suppression sans corps 204.
   Une pagination ordinaire rend 200, pas 206. Laisser les erreurs serveur
   inattendues au mécanisme commun sans les convertir en succès ou en 400.
4. Toute opération list de contrôleur/service retourne DynamicListDto avec
   data pour le lot et count pour le total filtré et autorisé. start est un
   décalage exact depuis zéro, limit est strictement positif et borné. Appliquer
   les filtres et la pagination au stockage. Le service sélectionne la
   méthode selon les critères demandés et lui passe les valeurs. Le repository
   fixe un tri stable adapté à chaque liste ou grille, même filtrée.
   Aucun DTO de recherche conditionnel ni tri issu de
   la requête HTTP ne doit piloter la requête en base. Le service construit
   un `Pageable` sans tri à partir des seules bornes validées. Ne jamais
   relayer un `Pageable` HTTP brut, charger tous les objets en mémoire
   ou arrondir start/limit vers une autre page.
5. Garder le contrôleur sans métier, transaction ou repository. Spring lie les
   paramètres et objets typés ; le service valide et exécute le cas d'usage.

## Intégrer les modèles

Le [skill services/CRUD](../jvm-services/SKILL.md#modèles-java-et-kotlin) fournit
les modèles cohérents dans les deux langages : contrôleur avec 201/Location et
GET de liste, service list transactionnel selon le besoin, Converter et stockage.
Il fournit également :

- DynamicListDto [Java](../jvm-services/assets/DynamicListDto.java.template)
  et [Kotlin](../jvm-services/assets/DynamicListDto.kt.template), enveloppe
  générique commune dont le nom demandé est conservé sans marqueur Api.
- OffsetPageable [Java](../jvm-services/assets/OffsetPageable.java.template)
  et [Kotlin](../jvm-services/assets/OffsetPageable.kt.template), adaptateur
  interne à `__PACKAGE__.impl` qui conserve le décalage exact, même non
  multiple de limit. Toute signature paginée de repository Spring Data
  emploie l'interface `Pageable`, quel que soit le nom de la méthode.

Réutiliser les composants déjà intégrés. Adapter les packages, le stockage et
les bornes de pagination au module. Suivre les [règles des repositories](../../../docs/development/patterns/jvm-repositories.md)
pour charger la page d'entités. Seul un type métier propre au contrat externe
prend le marqueur Api.
Le count et les données utilisent les mêmes filtres, droits, tenant et règles
de déduplication. Les modèles Foo n'ajoutent pas de filtre métier fictif.

## Vérifier

Reconstituer les URL à partir des mappings de classe et de méthode. Vérifier
le pluriel de chaque nom de ressource, y compris dans les chemins imbriqués
et dans `Location`. Vérifier que la collection est déclarée une seule fois et
que seuls les contrats tiers portent `exposed` et les noms en `Api`.
Compiler et tester les verbes,
statuts/corps/Location, pagination vide ou non alignée, paramètres invalides,
total filtré et accès aux composantes du bon parent. Ne pas présenter une
simple conformité du chemin comme preuve de conformité de la couche service.
