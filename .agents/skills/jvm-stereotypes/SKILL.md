---
name: jvm-stereotypes
description: >-
  Définir le rôle et le nom d'une classe, interface ou object Java/Kotlin, créer un
  DTO ou une ressource, choisir un stéréotype, appliquer Lombok aux DTO Java ou
  distinguer front interne et contrat externe exposé. À consulter avant d'écrire un type ou
  de changer sa responsabilité ; ne force pas de suffixe sans rôle pertinent.
---

# Stéréotypes Java/Kotlin

Lire le [pattern commun](../../../docs/development/patterns/jvm-stereotypes.md)
avant d'écrire le type. Il est la référence des suffixes, des distinctions de
responsabilité et du périmètre Api. Respecter aussi les règles spécifiques du
traitement, notamment scheduler, asynchrone ou
[contrôleurs et services](../../../docs/development/patterns/jvm-services.md)
lorsqu'elles s'appliquent.
Choisir aussi le domaine et les dépendances selon le
[pattern des packages](../../../docs/development/patterns/jvm-packages.md),
récursif en Java et Kotlin, avec contrats visibles et détails dans impl.

## Classifier et nommer

1. Identifier le langage du module et le rôle réel de la classe. Examiner ses
   données, ses opérations, ses appelants et sa place dans les couches.
2. Si le type peut être une Resource, lire le critère de cycle de vie métier et
   l'exemple Personne/Adresse du pattern. Déterminer dans le SI s'il a un cycle
   de vie propre ou s'il est une composante dépendante d'un parent, en s'appuyant
   d'abord sur le modèle et les décisions existantes. Un id technique, une table
   ou une URL ne tranchent pas ce choix. Ne pas inventer une identité ou un
   endpoint pour transformer une composante en ressource.
3. Choisir le stéréotype sémantique le plus précis et le suffixe anglais du
   pattern. Une annotation Component ne remplace pas ce choix. Sans stéréotype
   pertinent, conserver un nom métier précis sans suffixe inventé.
   Si le type implémente une interface et porte son code concret, Impl peut
   suivre le nom du contrat et son stéréotype : FooServiceImpl, FooComponentImpl,
   FooBuilderImpl, FooFactoryImpl, etc. Le rôle reste celui placé avant Impl.
   Le duo interface/implémentation est facultatif : FooService peut être une
   classe concrète unique si les frontières de packages le permettent. Un service
   caché et consommé de l'extérieur nécessite un contrat public ; ne pas déplacer
   une dépendance au repository interne vers une classe publique pour éviter ce duo.
   Ne pas créer une interface ou un type Impl sans besoin.
4. Identifier le consommateur. Pour le front de l'application, choisir
   FooController, FooResource et FooDto, même avec Swagger ou ReDoc. Réserver
   Api aux contrats publiés pour des applications tierces hors de notre contrôle.
   Vérifier le segment `exposed` de la [route](../jvm-rest-api/SKILL.md).
   Placer Api immédiatement avant Resource, Dto, Controller ou Service. Ne pas transmettre
   ce marqueur aux rôles du moteur : un service métier appelé directement par un
   ApiController ne devient pas automatiquement un ApiService.
   **ApiService est facultatif** : justifier son besoin (orchestration, adaptation
   ou unité de travail propre à la frontière) avant de le créer, puis vérifier
   si un service existant couvre déjà cette responsabilité. Pour réunir deux
   appels REQUIRED dans une transaction, suivre l'exemple du pattern : méthode
   englobante transactionnelle, appels proxifiés synchrones et même gestionnaire.
5. Vérifier la cohérence d'un renommage avec les usages et contrats existants.
   Ne pas élargir une création à un renommage général hors du périmètre demandé.

## Choisir les modèles utiles

| Rôle | Java | Kotlin |
| --- | --- | --- |
| Marqueur DTO | [Dto](assets/Dto.java.template) | [Dto](assets/Dto.kt.template) |
| Contrat de ressource | [Resource](assets/Resource.java.template) | [Resource](assets/Resource.kt.template) |
| Exemple DTO | [ExampleDto](assets/ExampleDto.java.template) | [ExampleDto](assets/ExampleDto.kt.template) |
| Exemple Resource | [ExampleResource](assets/ExampleResource.java.template) | [ExampleResource](assets/ExampleResource.kt.template) |
| Wrapper par proxy | [ServiceWrapper](assets/ServiceWrapper.java.template) | [ServiceWrapper](assets/ServiceWrapper.kt.template) |
| Builder fluide | [ExampleBuilder](assets/ExampleBuilder.java.template) | [ExampleBuilder](assets/ExampleBuilder.kt.template) |

Utiliser le même `__MARKER_PACKAGE__` partagé pour Dto et Resource, par exemple
`com.calinfo.myapp.common`. Les exemples concrets importent ces marqueurs depuis
leur domaine `__MODEL_PACKAGE__`, par exemple `com.calinfo.myapp.app.invoice`.
Adapter noms et identifiant au besoin. La Resource garde son suffixe spécifique.
L'enveloppe générique de listes DynamicListDto conserve explicitement ce nom,
sans Api, selon le [contrat de pagination](../../../docs/development/patterns/jvm-rest-api.md).
Les types métier contenus suivent toujours leur stéréotype et frontière Api.
Un Impl final est autorisé lorsqu'il désigne l'implémentation d'une interface,
sans l'imposer aux classes qui implémentent seulement les marqueurs fournis.
Réutiliser les marqueurs déjà intégrés plutôt que déclarer un second contrat.
La qualification du cycle de vie précède le modèle Resource : dans l'exemple
de l'article, une adresse autonome peut être AddressResource, tandis qu'une
adresse dépendante de Personne reste une composante, nommée AddressDto seulement
si elle sert au transfert. Ajouter Api à ces noms uniquement pour un contrat
externe. Cette règle est la même en Java et Kotlin.

En Java, Dto étend Serializable et Resource étend Dto avec getId() et un setter
void. Les DTO concrets et leurs sous-types utilisent Getter/Setter, sans Data.
Préserver les accesseurs écrits et vérifier les réglages Lombok hérités.

En Kotlin natif, Resource expose var id. Si le marqueur Resource est une
interface Java existante, employer
[le modèle d'interopérabilité](assets/ExampleResourceInterop.kt.template) avec
les méthodes getId/setId explicites et un champ de stockage distinct. Employer
les propriétés natives pour les accesseurs Kotlin. Vérifier le build mixte
si Kotlin consomme des accesseurs générés sur des classes Java.

Pour tout stéréotype en Java ou Kotlin, placer `@Slf4j` sur chaque classe
qui émet des logs et utiliser `log` sans déclarer de champ. Suivre le
[guide de compilation](../../../docs/development/kotlin-spring.md#loggers-java-et-kotlin).

Les wrappers illustrent l'enveloppement d'une cible via un handler explicite
du projet ; ne pas introduire un SDK métier externe pour recopier l'exemple.
Les builders possèdent une entrée statique/companion et des étapes d'instance.
Les Utils, Constants et Context respectent leurs invariants du pattern,
notamment l'absence d'état par usage ou le nettoyage de ThreadLocal.
Un Converter Java/Kotlin n'est pas une classe injectée : ne pas le déclarer
comme bean injectable et ne pas l'injecter dans les composants appelants.
Il copie les propriétés sans règle métier ni accès aux données ; le service
l'instancie directement et porte les décisions du cas d'usage.
Vérifier ce point lors de la création ou de la modification d'un convertisseur.

## Relecture

Pour un type Exception, lire le [pattern des exceptions](../../../docs/development/patterns/jvm-exceptions.md)
et rattacher le sous-type à l'une des quatre bases RuntimeException extensibles.
Le suffixe seul ne définit ni la catégorie ni sa journalisation ou son rollback.

Justifier brièvement le rôle dans la documentation française près du type,
sans commentaire de remplissage. Vérifier le suffixe, son éventuel Impl final,
la justification d'un couple interface/implémentation, la frontière Api, les
contrats et le langage, ainsi que l'absence d'injection d'un Converter ; justifier aussi le cycle de vie propre d'une Resource
par rapport à une composante, et la nécessité réelle d'un éventuel ApiService.
S'il porte une orchestration transactionnelle commune, vérifier le rollback
d'ensemble avec les règles du projet. Si une ambiguïté d'architecture déterminante
subsiste après lecture du domaine, expliciter la question métier à clarifier.
Compiler et tester les comportements concernés.
Ne pas présenter la simple présence d'un suffixe comme une preuve de conformité.
