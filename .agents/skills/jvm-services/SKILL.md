---
name: jvm-services
description: >-
  Créer ou modifier un contrôleur Spring, un service métier, une opération CRUD,
  une conversion Resource/Dto vers Entity, une frontière transactionnelle ou
  l'homogénéité des méthodes et URL en Java/Kotlin. Utiliser pour répartir les
  responsabilités entre contrôleur passe-plat, service, repository et Converter.
---

# Contrôleurs et services Java/Kotlin

Lire le [pattern commun](../../../docs/development/patterns/jvm-services.md) et
les [stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md) avant
de coder. Les fiches portent les règles ; ce skill guide leur intégration.
Choisir le domaine et les frontières selon le
[pattern des packages](../../../docs/development/patterns/jvm-packages.md).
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
2. Déterminer Resource/Dto selon le domaine et le rôle réel des types. Utiliser
   Api avant Controller, Resource ou Dto pour une frontière documentée ; ne pas
   propager Api dans le moteur. Vérifier le besoin réel avant tout ApiService.
3. Prévoir un contrôleur sans transaction, intelligence métier ni repository.
   Recevoir des objets typés avec RequestBody et laisser Spring les désérialiser.
   Le contrôleur passe les paramètres au service approprié ; il ne convertit
   pas lui-même la requête en entité.
4. Placer les règles métier et décisions sur les identifiants dans le service.
   Choisir ses transactions opération par opération. Une interface avec Impl
   est possible, une classe concrète seule aussi si les frontières le permettent.
   Le CRUD fourni consomme un repository d'écriture interne : conserver son
   interface publique et son implémentation dans impl.
5. Prévoir les Converter nécessaires : copie de propriétés uniquement, sans
   injection, bean, accès aux données ou règle métier. Le service les instancie
   directement. Pour update, mapper les champs autorisés sur l'entité chargée,
   sans écraser son identifiant, sa version ou ses relations non concernées.

## Modèles Java et Kotlin

| Responsabilité | Java | Kotlin |
| --- | --- | --- |
| Entrée HTTP typée et délégation | [FooApiController](assets/FooApiController.java.template) | [FooApiController](assets/FooApiController.kt.template) |
| Contrat de service visible du domaine | [FooService](assets/FooService.java.template) | [FooService](assets/FooService.kt.template) |
| Service interne portant le métier et les transactions | [FooServiceImpl](assets/FooServiceImpl.java.template) | [FooServiceImpl](assets/FooServiceImpl.kt.template) |
| Représentation exposée | [FooApiResource](assets/FooApiResource.java.template) | [FooApiResource](assets/FooApiResource.kt.template) |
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
d'écriture, convertisseur, handler et adaptateur de pagination. L'entité, les
contrats de service/lecture et les types publics restent hors impl.
Remplacer __MARKER_PACKAGE__ par celui des marqueurs Dto/Resource intégrés, puis renommer Foo
partout selon le domaine. Réutiliser les marqueurs du
[skill des stéréotypes](../jvm-stereotypes/SKILL.md) ; ne pas ajouter de dépendance
à un projet privé. En Kotlin sur un marqueur Java existant, suivre son modèle
d'interopérabilité plutôt que supposer que override var implémente les accesseurs.
__EXCEPTION_PACKAGE__ désigne les contrats publics intégrés du
[skill exceptions](../jvm-exceptions/SKILL.md). Les exceptions Foo spécialisent
BusinessException ; le handler de domaine précise le 404 avant le fallback
global, qui traite les autres erreurs métier en 400.
Adapter les catalogues [anglais](assets/messages/messages.properties),
[français](assets/messages/messages_fr.properties) et
[espagnol](assets/messages/messages_es.properties) au client avec les codes communs,
selon le [pattern i18n](../../../docs/development/patterns/jvm-i18n.md).
Les handlers renvoient code et arguments, sans MessageSource HTTP ni message
traduit. Le service de traduction backend est réservé aux canaux sans front.

L'exemple suppose une API documentée, un id Long généré et un label non blanc.
Ses politiques d'id, erreurs et transactions sont illustratives : les adapter
aux règles du projet. Le chemin private ne remplace pas sa sécurité.
La création retourne 201 avec Location et une représentation typée. Le GET de
liste retourne DynamicListDto, avec start=0/limit=50 par défaut et limit<=200
dans ce modèle ; le développeur adapte ces bornes. Le service traite start comme
un décalage exact, trie par id et renvoie le total avant pagination dans count.
Le Converter ne prend aucune décision de pagination ou de comptage.
JPA et Lombok Java sont les technologies du modèle, pas une migration imposée
à un autre stockage ou à Kotlin. Aucun outil de mapping supplémentaire n'est
requis par la comparaison avec Dozer.

Ne pas déplacer le corps de ce FooServiceImpl hors impl pour supprimer le contrat :
il dépend de FooWriteRepository interne. Une classe concrète unique reste possible
dans d'autres cas compatibles avec les frontières, selon le pattern des packages.
Réutiliser les composants existants plutôt que dupliquer le CRUD, l'enveloppe
commune DynamicListDto, le gestionnaire d'erreurs ou les configurations.

## Relire et vérifier

Documenter en français les responsabilités et les invariants concernés près
du code. Vérifier les entrées typées, les frontières contrôleur/service, le
Converter non injectable sans métier, les transactions nécessaires et les noms
homogènes. Compiler Java/Kotlin avec les dépendances du projet. Tester les
frontières publiques/impl et la séparation lecture/écriture, puis les
comportements touchés, notamment CRUD et erreurs, préservation de l'identifiant
sur update, 201/Location, pagination non alignée et count total, et rollback
commun si plusieurs services participent à l'opération.
Vérifier aussi les codes et langues, les logs à la frontière responsable et
l'absence de catch englobant la méthode uniquement pour journaliser.
