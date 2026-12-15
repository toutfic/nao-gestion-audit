---
name: jvm-services
description: >-
  Créer ou modifier un contrôleur Spring, un service métier, une opération CRUD,
  une entité ou un repository Spring Data JPA. Concevoir ou relire les requêtes
  dérivées, les critères de recherche, les tris, la pagination et les @Query.
  Mettre en place une conversion Resource/Dto vers Entity ou une frontière
  transactionnelle en Java/Kotlin. Harmoniser les méthodes et les URL.
---

# Contrôleurs et services Java/Kotlin

Lire le [pattern commun](../../../docs/development/patterns/jvm-services.md) et
les [stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md) avant
de coder. Les fiches portent les règles ; ce skill guide leur intégration.
Choisir le domaine et les frontières selon le
[pattern des packages](../../../docs/development/patterns/jvm-packages.md).
Pour un accès aux données, lire les [règles des repositories](../../../docs/development/patterns/jvm-repositories.md).
Pour une route, un statut HTTP, une composante ou une liste, lire aussi le
[pattern URL et pagination](../../../docs/development/patterns/jvm-rest-api.md).
Appliquer le [pattern des exceptions](../../../docs/development/patterns/jvm-exceptions.md)
et intégrer ou réutiliser ses bases et handlers : aucune dépendance applicative
privée n'est nécessaire, les sources communes sont embarquées.

## Préparer le développement

1. Identifier le langage du module, le contrat HTTP, les services/repositories
   existants et les opérations comparables. Reprendre le vocabulaire retenu
   pour les méthodes et les URL ; les opérations applicatives CRUD s'appellent
   create/read/update/delete. Garder les signatures des bibliothèques intactes.
   Suivre le contrat jusqu'au client disponible pour vérifier la
   [correspondance des domaines](../../../docs/development/patterns/jvm-packages.md#domaines-communs-au-front-et-au-back).
2. Déterminer Resource/Dto et identifier le client. Pour le front, utiliser
   FooController et FooResource, même avec Swagger ou ReDoc. Réserver Api et
   le segment `exposed` aux contrats publiés pour des tiers hors de notre
   contrôle. Vérifier le besoin réel avant tout ApiService.
3. Prévoir un contrôleur sans transaction, intelligence métier ni repository.
   Toujours mettre chaque nom de ressource au pluriel dans l'URL, même
   pour read, update et delete sur un objet unique.
   Placer la collection sur la classe avec `@RequestMapping`, sauf exception
   motivée. Les mappings de méthode restent relatifs, par exemple `/{id}`.
   Recevoir des objets typés avec RequestBody et laisser Spring les désérialiser.
   Le contrôleur passe les paramètres au service approprié ; il ne convertit
   pas lui-même la requête en entité.
4. Placer les règles métier et décisions sur les identifiants dans le service.
   Appliquer les [règles DEBUG](../../../docs/development/patterns/jvm-logging.md).
   Tracer les choix métier, les valeurs déterminantes, les validations et les
   retours anticipés. Distinguer les recherches sans résultat et les résultats
   trouvés sans exposer le contenu des objets.
   Choisir ses transactions opération par opération. Une interface avec Impl
   est possible, une classe concrète seule aussi si les frontières le permettent.
   Le CRUD fourni consomme un repository d'écriture interne : conserver son
   interface publique et son implémentation dans impl.
5. Identifier l'entité et définir les variantes de lecture. Le service choisit
   une méthode et fournit des valeurs. Le repository déclare les critères,
   les opérateurs et le tri. Refuser les prédicats fournis par l'appelant,
   les DTO de filtres conditionnels, les motifs `LIKE` préparés par le service
   et tout tri passé en paramètre. Préférer les méthodes standard ou dérivées
   Spring Data JPA. Justifier chaque `@Query` et garder ses éventuels fragments
   constants dans le repository. Éviter le SQL natif, y compris via JDBC.
   Les lectures retournent des entités complètes par défaut. Pour tout contrat,
   privilégier les interfaces standard adaptées aux paramètres et aux retours.
   Toute méthode paginée de repository Spring Data, y compris pour une grille
   ou une recherche filtrée, accepte `org.springframework.data.domain.Pageable`.
   Le service construit un `Pageable` sans tri à partir des bornes validées,
   sans jamais relayer directement un `Pageable` issu de la requête HTTP.
6. Prévoir les Converter nécessaires pour copier les propriétés sans
   injection, bean, accès aux données ou règle métier. Le service les instancie
   directement. Pour update, mapper les champs autorisés sur l'entité chargée,
   sans écraser son identifiant, sa version ou ses relations non concernées.

## Modèles Java et Kotlin

| Responsabilité | Java | Kotlin |
| --- | --- | --- |
| Entrée HTTP du front et délégation | [FooController](assets/FooController.java.template) | [FooController](assets/FooController.kt.template) |
| Contrat de service visible du domaine | [FooService](assets/FooService.java.template) | [FooService](assets/FooService.kt.template) |
| Service interne portant le métier et les transactions | [FooServiceImpl](assets/FooServiceImpl.java.template) | [FooServiceImpl](assets/FooServiceImpl.kt.template) |
| Représentation du front | [FooResource](assets/FooResource.java.template) | [FooResource](assets/FooResource.kt.template) |
| État persistant | [FooEntity](assets/FooEntity.java.template) | [FooEntity](assets/FooEntity.kt.template) |
| Contrat de lecture visible, sans méthodes d'écriture | [FooReadRepository](assets/FooReadRepository.java.template) | [FooReadRepository](assets/FooReadRepository.kt.template) |
| Accès de persistance interne dans impl | [FooWriteRepository](assets/FooWriteRepository.java.template) | [FooWriteRepository](assets/FooWriteRepository.kt.template) |
| Conversion sans métier ni injection | [FooConverter](assets/FooConverter.java.template) | [FooConverter](assets/FooConverter.kt.template) |
| Erreur de ressource absente | [FooNotFoundException](assets/FooNotFoundException.java.template) | [FooNotFoundException](assets/FooNotFoundException.kt.template) |
| Validation métier codée | [FooValidationException](assets/FooValidationException.java.template) | [FooValidationException](assets/FooValidationException.kt.template) |
| Traduction HTTP des erreurs | [FooExceptionHandler](assets/FooExceptionHandler.java.template) | [FooExceptionHandler](assets/FooExceptionHandler.kt.template) |
| Enveloppe générique de toute opération list | [DynamicListDto](assets/DynamicListDto.java.template) | [DynamicListDto](assets/DynamicListDto.kt.template) |
| Adaptation Spring Data d'un décalage exact start | [OffsetPageable](assets/OffsetPageable.java.template) | [OffsetPageable](assets/OffsetPageable.kt.template) |

Choisir une seule langue par composant. Remplacer __PACKAGE__ par le domaine
public, par exemple com.calinfo.myapp.app.foo. Les fichiers déclarant
__PACKAGE__.impl vont dans son sous-package impl : service concret, repository
d'écriture, convertisseur et handler. L'entité, les contrats de service et
de lecture et leurs types publics restent hors impl. Garder `OffsetPageable`
dans `__PACKAGE__.impl` avec le service. Dto, Resource et DynamicListDto
partagent le package `__MARKER_PACKAGE__`, par exemple
`com.calinfo.myapp.common`. Renommer Foo selon le domaine et
réutiliser les marqueurs du
[skill des stéréotypes](../jvm-stereotypes/SKILL.md) ; ne pas ajouter de dépendance
à un projet privé. En Kotlin sur un marqueur Java existant, suivre son modèle
d'interopérabilité plutôt que supposer que override var implémente les accesseurs.
`__EXCEPTION_PACKAGE__` désigne le package global, par exemple `com.calinfo.myapp.common.exception`, du
[skill exceptions](../jvm-exceptions/SKILL.md). Les exceptions Foo spécialisent
BusinessException ; le handler de domaine précise le 404 avant le fallback
global, qui traite les autres erreurs métier en 400.
Adapter les catalogues [anglais](assets/messages/messages.properties),
[français](assets/messages/messages_fr.properties) et
[espagnol](assets/messages/messages_es.properties) au client avec les codes communs,
selon le [pattern i18n](../../../docs/development/patterns/jvm-i18n.md).
Les handlers renvoient code et arguments, sans MessageSource HTTP ni message
traduit. Le service de traduction backend est réservé aux canaux sans front.

L'exemple sert le front sur `/api/v1/foos`, avec un id Long généré et un label
non blanc. Adapter les politiques d'id, d'accès, d'erreurs et de transactions
au projet.
La création retourne 201 avec Location et une représentation typée. Le GET de
liste retourne DynamicListDto, avec start=0/limit=50 par défaut et limit<=200
dans ce modèle. Le développeur adapte ces bornes. Le service transmet le
décalage exact et la taille via `OffsetPageable` et renvoie le total dans
count. `findAllByOrderByIdAsc` est un exemple. Pour chaque cas d'usage,
fixer dans le repository un ordre métier stable adapté aux données.
Le Converter ne prend aucune décision de pagination ou de comptage.
Les accesseurs Lombok concernent les DTO Java. En Java et Kotlin, chaque
classe qui journalise porte `@Slf4j` et utilise `log` sans déclaration manuelle.
Voir les [prérequis de compilation](../../../docs/development/kotlin-spring.md#loggers-java-et-kotlin).
Aucun outil de mapping supplémentaire n'est nécessaire.

Ne pas déplacer le corps de ce FooServiceImpl hors impl pour supprimer le contrat :
il dépend de FooWriteRepository interne. Une classe concrète unique reste possible
dans d'autres cas compatibles avec les frontières, selon le pattern des packages.
Réutiliser les composants existants plutôt que dupliquer le CRUD, l'enveloppe
commune DynamicListDto, le gestionnaire d'erreurs ou les configurations.

## Relire et vérifier

Vérifier la cohérence entre le consommateur, les noms et l'URL finale.
Lire le repository seul, méthodes héritées comprises. Pouvoir expliquer
les résultats, les conditions et l'ordre sans ouvrir un appelant. Vérifier
ensuite qu'aucun appelant ne construit la requête. Pour chaque `@Query`,
identifier la limite de la dérivation. Vérifier la justification des projections DTO.
[Documenter en français](../../../docs/development/documentation.md) les responsabilités
en Javadoc ou KDoc. Ajouter des commentaires `//` aux décisions non évidentes,
notamment pour les droits, les transactions et les règles d'ordre. Vérifier
que chaque partie d'un contrat important explique ce qu'elle attend de l'autre.
Vérifier les entrées typées, les frontières contrôleur/service, le
Converter non injectable sans métier, les transactions nécessaires et les noms
homogènes. Compiler Java/Kotlin avec les dépendances du projet. Tester les
frontières publiques/impl et la séparation lecture/écriture, puis les
comportements touchés, notamment CRUD et erreurs, préservation de l'identifiant
sur update, 201/Location, pagination non alignée et count total, et rollback
commun si plusieurs services participent à l'opération.
Vérifier aussi les codes et langues, les logs à la frontière responsable et
l'absence de catch englobant la méthode uniquement pour journaliser.
