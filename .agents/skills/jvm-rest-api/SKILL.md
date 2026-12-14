---
name: jvm-rest-api
description: >-
  Définir ou modifier les URL de contrôleurs Spring Java/Kotlin, leur version,
  les verbes et statuts HTTP, des routes de composantes ou ressources autonomes,
  ou une liste paginée DynamicListDto avec start/limit et filtres de relation.
---

# URL et listes d'API Java/Kotlin

Lire le [pattern HTTP et pagination](../../../docs/development/patterns/jvm-rest-api.md)
et les [responsabilités contrôleur/service](../../../docs/development/patterns/jvm-services.md).
Appliquer les [stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md)
avant de qualifier un objet Resource ou Dto.

## Concevoir le contrat

1. Examiner les routes, la version et les conventions déjà publiées. Choisir
   des noms anglais, au pluriel pour les collections, en minuscules avec tirets.
   Préférer /api/v1 ; la variante ?version=1 doit réellement router la version.
   Préserver la casse des valeurs et identifiants opaques. Ne pas lancer une
   migration générale des anciennes routes hors du changement demandé.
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
   les filtres et la pagination au stockage avec un tri stable ; ne pas charger
   tous les objets en mémoire ni arrondir start/limit vers une autre page.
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
  Spring Data illustratif qui conserve l'offset, même non multiple de limit.

Réutiliser les composants déjà intégrés. Adapter les packages, le stockage et
les bornes de pagination au module ; ne pas imposer JPA à un autre backend.
Un type contenu conserve son éventuel Api selon la frontière documentée.
Le count et les données utilisent les mêmes filtres, droits, tenant et règles
de déduplication. Les modèles Foo n'ajoutent pas de filtre métier fictif.

## Vérifier

Compiler dans le langage du module et tester les contrats touchés : verbes,
statuts/corps/Location, pagination vide ou non alignée, paramètres invalides,
total filtré et accès aux composantes du bon parent. Ne pas présenter une
simple conformité du chemin comme preuve de conformité de la couche service.
