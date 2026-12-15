# Repositories et persistance métier Java/Kotlin

## Règle d'or

**La lecture du repository seul doit suffire pour comprendre ce que la base
sélectionne, compte ou modifie.** Sans ouvrir le service appelant, pouvoir
décrire le résultat, les champs comparés, les opérateurs, les conditions de
visibilité, les jointures utiles et l'ordre éventuel.

Le repository fixe la requête. L'appelant fournit les **valeurs** liées à des
critères explicites. Pour `a = :b`, passer la valeur de `b`. Ne jamais passer
l'expression `a = b`, le nom de la colonne ou l'opérateur.

| Besoin | À proscrire | À privilégier |
| --- | --- | --- |
| Filtrer par statut | `search(filter)` où le filtre décide du `WHERE` | `findByStatusOrderByIdAsc(status)` |
| Chercher un texte dans un libellé | `search(pattern)` où l'appelant ajoute les jokers de `LIKE` | `findByLabelContainingIgnoreCaseOrderByIdAsc(label)` avec le texte littéral |
| Lister par date décroissante puis identifiant croissant | `findAll(order)`, `findAll(sort)` ou un `Pageable` dont l'appelant fixe le tri | `findAllByOrderByUpdatedAtDescIdAsc(page)` avec une pagination sans tri |
| Lire par trois clés | Un DTO dont les propriétés actives dépendent du contexte | `findByPortfolioIdAndReceiptActorAndReceiptKey(portfolioId, receiptActor, receiptKey)` |

### Critères variables et cas distincts

- Proscrire les fragments de requête, les prédicats, `Specification`, `Example`
  et les objets `search` ou `filters` qui délèguent la construction du `WHERE`
  à l'appelant. Un type explicite ne suffit pas à rendre lisible un prédicat.
  Une liste d'identifiants pour un `…IdIn` explicite reste une collection de valeurs.
- Un écran peut proposer plusieurs filtres. Le service valide les entrées,
  choisit la méthode adaptée et transmet les valeurs nommées. Par exemple,
  distinguer `findByPortfolioIdOrderByIdAsc` de
  `findByPortfolioIdAndStatusOrderByIdAsc`. Proscrire le DTO de recherche
  dont les propriétés sont activées ou ignorées selon leur contenu, des
  drapeaux, des valeurs sentinelles ou des expressions SpEL. Remplacer un
  DTO par plusieurs arguments qui activent silencieusement les mêmes branches
  ne résout rien. Par exemple, ne pas utiliser une chaîne vide pour désactiver
  un critère de statut dans `(:status = '' or a.status = :status)`.
- Conserver les contraintes d'habilitation et de tenant dans chaque variante,
  y compris celle sans filtre facultatif. Appliquer les mêmes critères au
  total et aux données. Ne pas filtrer en mémoire après pagination.
- Fixer les propriétés et le sens du tri dans le nom dérivé ou dans la
  requête statique. Si deux ordres sont nécessaires, définir deux méthodes
  explicites. Proscrire les paramètres `order`, `Sort`, direction, colonne
  et tout autre moyen de modifier cet ordre depuis l'appelant.

### Pagination Spring Data

Appliquer la [règle des signatures](jvm-packages.md#contrats-visibles-et-périmètre-impl)
à **toute méthode paginée** d'un repository Spring Data, quel que soit son
nom ou son usage (liste, recherche filtrée, grille, sous-ressource). Déclarer
le paramètre avec l'interface `org.springframework.data.domain.Pageable`.
Le choix de `PageRequest` ou d'un adaptateur interne appartient à l'appelant.

`findAllByOrderByIdAsc` illustre uniquement la liste des Foo. Pour chaque
besoin, fixer dans le repository l'ordre métier et une clé unique de départage.
Par exemple, une grille filtrée qui affiche les dernières modifications en
premier peut utiliser `findByStatusOrderByUpdatedAtDescIdAsc(status, page)`.
Dans les deux cas, déclarer `Pageable page` en Java ou `page: Pageable` en Kotlin.

Pour la pagination, seuls le décalage et la taille varient. Comme `Pageable` peut porter un tri,
le service construit une pagination **sans tri** à partir des bornes validées.
Ne jamais transmettre directement un `Pageable` issu de la requête HTTP.
Dans les modèles, `OffsetPageable` reste interne à `__PACKAGE__.impl` et
renvoie `Sort.unsorted()`. Il conserve le décalage exact, même non aligné,
selon le [contrat de pagination](jvm-rest-api.md#contrat-de-pagination).

## Partir de l'entité

Pour une nouvelle lecture ou écriture métier en base relationnelle, privilégier
**Spring Data JPA**. Identifier l'entité persistée, son identifiant et ses
relations. Réutiliser son mapping ou le créer s'il manque. Chaque repository
manipule une entité de référence, par exemple `FooEntity` avec un id de type
`Long`. Une jointure avec une autre entité ne change pas ce rôle.

| Besoin | Contrat dans le domaine de Foo |
| --- | --- |
| Lire | `FooEntity` et `FooReadRepository` publics, hors de `impl`. `FooRepository` convient si son contrat est exclusivement en lecture. |
| Alimenter une grille avec des lectures spécifiques | `FooGridRepository` public, si ce découpage a un intérêt. Réutiliser le contrat de lecture existant lorsqu'il suffit. |
| Créer, modifier ou supprimer | `FooWriteRepository` sous `impl`. Les écritures passent par le service du domaine, qui porte les décisions métier et les transactions nécessaires. |

N'ajouter que les opérations utiles. Vérifier les méthodes héritées, car
`JpaRepository` et `CrudRepository` exposent des écritures. Pour un contrat
public, sélectionner les lectures sur le marqueur `Repository<FooEntity, Long>`.
Un autre domaine passe par les contrats publics du domaine propriétaire pour
consulter ses données. Respecter les [frontières de packages](jvm-packages.md).

## Choisir la requête

1. Réutiliser une opération standard ou **dériver la requête du nom de la
   méthode**. Le nom exprime les critères et le tri avec les propriétés
   Java/Kotlin de l'entité. Par exemple, `findByLabelOrderByIdAsc` sélectionne
   les objets de même libellé par identifiant croissant.
2. **Réserver `@Query` aux besoins impossibles à exprimer par une méthode
   standard ou dérivée.** Justifier cette limite près de la méthode. Utiliser
   du JPQL statique ou, avec Hibernate, du HQL. Ne pas écrire une requête à la
   main uniquement pour raccourcir un nom ou regrouper des cas distincts.
3. Éviter le SQL natif, y compris en JDBC. Le réserver à une impossibilité
   avérée des solutions précédentes. Isoler l'exception dans la persistance
   du domaine et documenter le besoin précis et la dépendance au SGBD.

### Fragments constants dans une requête indispensable

Une annotation telle que
`@Query("select a from AssignmentEntity a where " + VISIBLE + FILTER + " order by a.updatedAt desc, a.id asc")`
est acceptable si les fragments sont des **constantes de compilation lisibles
dans le même repository**. Utiliser des chaînes `static final` en Java ou
`const val` en Kotlin. La lecture de ces constantes doit suffire à reconstituer
tous les prédicats. Les réutiliser pour le comptage si la sélection est
identique, sans le tri.

Vérifier ensuite les paramètres séparément. Un fragment `FILTER` constant ne
rend pas acceptable un objet dont certaines propriétés activent des branches
du `WHERE` ni un motif `LIKE` construit dans le service. Pour un texte littéral,
la requête définit les champs, la comparaison, la gestion de la casse et des
jokers. Vérifier notamment le comportement de `%` et `_`.

Le contrôleur délègue et le service orchestre les repositories. Garder les
requêtes hors de ces deux couches. La présence de SQL dans un ancien service
ne justifie pas de reproduire ce choix. Cette règle vise la persistance métier.
Les [migrations Liquibase](liquibase-migrations.md) et les mécanismes techniques
du [kit scheduler](java-scheduler.md), dont le verrou JDBC, suivent leurs
propres conventions.

## Résultats du repository

Retourner par défaut les **entités complètes**. Pour une lecture unique, utiliser
`Optional<FooEntity>` en Java. En Kotlin, utiliser `FooEntity?` pour un contrat
natif nullable ou conserver `Optional<FooEntity>` si la signature Spring Data
ou le contrat Java l'utilise, comme `findById` dans le modèle CRUD.
Pour plusieurs résultats, choisir `List<FooEntity>`, `Stream<FooEntity>`
ou, pour une requête paginée, `Page<FooEntity>`. Conserver le chargement des
relations adapté au besoin. Récupérer une entité n'impose pas de charger
immédiatement tout son graphe.

Exemples de signatures à sélectionner selon le besoin dans le repository de
lecture de `FooEntity`, dont les propriétés sont `id` et `label`.

```java
/** Un libellé peut correspondre à plusieurs objets. L'id stabilise leur ordre. */
List<FooEntity> findByLabelOrderByIdAsc(String label);
```

```kotlin
/** Un libellé peut correspondre à plusieurs objets. L'id stabilise leur ordre. */
fun findByLabelOrderByIdAsc(label: String): List<FooEntity>
```

Une lecture par `Stream` garde des ressources ouvertes. Le service consomme et
ferme le flux dans la transaction de lecture avant de rendre la main, avec
[try-with-resources en Java ou use en Kotlin](jvm-resources.md).

Une projection DTO directe reste exceptionnelle. La justifier près de la méthode,
par exemple pour une agrégation ou pour éviter de charger des pièces binaires
volumineuses dans une grille. Un nom en `GridRepository` ne suffit pas à justifier
cette exception. Pour le parcours habituel, le [service](jvm-services.md)
contrôle les droits et utilise un Converter pour produire la représentation
cliente. Les opérations `list` de service et de contrôleur gardent leur
[enveloppe DynamicListDto](jvm-rest-api.md) avec le total filtré et autorisé.

## Contrôle avant livraison

1. Lire chaque méthode et ses constantes locales sans consulter ses appels.
   Décrire la requête en une phrase. Refuser la méthode si un appelant doit
   expliquer un prédicat, un champ actif ou le tri.
2. Contrôler les méthodes héritées et les appels. Vérifier que les services
   n'assemblent ni prédicat, ni motif de recherche, ni ordre de tri. Pour
   chaque `@Query`, vérifier pourquoi la dérivation est insuffisante.
3. Vérifier le type `Pageable` des paramètres de pagination et l'absence de
   tri à chaque appel. Tester aussi un décalage non aligné, le départage des
   égalités, le périmètre autorisé et le total. Justifier toute projection DTO.

Références Spring Data JPA pour la [dérivation des requêtes](https://docs.spring.io/spring-data/jpa/reference/jpa/query-methods.html)
et les [types de retour](https://docs.spring.io/spring-data/jpa/reference/repositories/query-return-types-reference.html).
