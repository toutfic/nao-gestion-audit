# Conventions de développement du projet

## Découvrir les patterns avant de coder

Avant de créer ou modifier un traitement, consulter le [catalogue des patterns](docs/development/patterns/index.md) et lire les fiches applicables. Identifier le besoin à partir du comportement demandé : une relance nocturne ou une synchronisation périodique relève du pattern scheduler même si la demande ne contient pas ce mot.

Pour un écran, un composant, un appel au back ou une erreur côté client, lire les
[conventions front](docs/development/patterns/frontend.md) et la
[procédure front](.agents/skills/frontend-development/SKILL.md). Elles s'appliquent
à tout framework. Pour piloter un ou plusieurs composants, consulter la
[fiche composants](docs/development/patterns/frontend-components.md). Pour traiter
un échec côté client, consulter la [fiche erreurs front](docs/development/patterns/frontend-errors.md).

Même si une seule couche change, vérifier que les [domaines métier communs](docs/development/patterns/jvm-packages.md#domaines-communs-au-front-et-au-back)
portent le même nom et couvrent le même périmètre au front et au back.
Appliquer les conventions propres à chaque côté du contrat.

Dans chaque domaine front, prévoir [un dossier par composant](docs/development/patterns/frontend.md#un-dossier-par-composant).
Y réunir TypeScript, HTML, CSS ou SCSS et l'éventuel service de pilotage externe.
Regrouper le service d'accès au back et ses modèles dans [`service/` du domaine](docs/development/patterns/frontend.md#services-et-modèles-du-domaine).
Choisir [View, Form ou List](docs/development/patterns/frontend.md#choisir-entre-view-form-et-list)
selon le rôle principal et conserver le même suffixe pour les rôles équivalents.

Les patterns JVM s'appliquent à **Java et Kotlin avec Spring**. Identifier le langage
du module avant de coder : utiliser les modèles Java dans un module Java et les
modèles Kotlin dans un module Kotlin. Dans un projet mixte, suivre la langue du
composant concerné. Lire les [règles Kotlin/Spring](docs/development/kotlin-spring.md)
pour les proxys, les signatures et le raccordement à l'infrastructure JVM.

## Portabilité des contrats

Appliquer la règle à **toutes les signatures**, dans toutes les couches.
Pour les paramètres, les retours et les dépendances injectées, préférer
l'interface standard du langage ou du framework lorsqu'elle exprime le besoin.
Garder le choix de l'implémentation concrète au point de construction. Vérifier
que changer d'implémentation compatible ne demande ni cast ni modification
du contrat. Ne pas créer une interface par classe pour appliquer ce principe.

Par exemple, exposer `List` pour une liste, même si le code crée une
`ArrayList`. Toute méthode paginée d'un repository Spring Data accepte
`Pageable`, quels que soient son nom, ses critères ou son ordre métier.
Les noms de méthodes et les tris des modèles illustrent leur cas d'usage.

## Loggers Java et Kotlin

Sur **chaque classe qui journalise**, placer `@Slf4j` de
`lombok.extern.slf4j.Slf4j` au-dessus de la déclaration et utiliser directement
`log` à tous les niveaux. Ne déclarer aucun champ de logger à la main, statique
ou non. Vérifier la [génération du logger](docs/development/kotlin-spring.md#loggers-java-et-kotlin)
à la compilation du module. Cette règle vaut aussi hors gestion des exceptions.

**Tracer systématiquement en DEBUG les décisions importantes**, y compris dans
le parcours nominal. Suivre les [règles de diagnostic](docs/development/patterns/jvm-logging.md)
pour chaque développement et revue Java/Kotlin. Au point de décision, indiquer
l'opération, la branche choisie et les valeurs non sensibles qui l'expliquent.
Couvrir aussi les retours anticipés, les traitements ignorés et les replis.
Utiliser `log.debug("… {}", valeur)` sans relire les données ni modifier le
niveau de logs du projet. En revue, vérifier que les traces permettent de
comprendre pourquoi le traitement a suivi ce chemin.

## Documentation obligatoire du code

À chaque intervention front ou back, appliquer les [règles de documentation](docs/development/documentation.md).
Écrire en français pour un nouvel arrivant ou une IA qui découvre un seul
fichier sans le contexte de la demande. Expliquer les responsabilités en
Javadoc, KDoc ou JSDoc. Dans les traitements, ajouter des commentaires `//`
au point de chaque décision non évidente pour expliquer son motif et le
risque évité. Compléter les explications manquantes dans le code touché.

Documenter les collaborations importantes des deux côtés. Nommer les classes,
méthodes ou événements liés et expliquer ce que chaque partie attend de l'autre,
y compris entre front et back. En revue, suivre les références dans les deux
sens et vérifier qu'on comprend pourquoi le code fonctionne ainsi. Corriger
les commentaires périmés, sans paraphraser les lignes évidentes ni recopier le chat.

## Ressources fermables

Pour un flux ou une ressource fermable, lire le
[pattern des ressources](docs/development/patterns/jvm-resources.md) et le
[skill jvm-resources](.agents/skills/jvm-resources/SKILL.md).
Celui qui ouvre ou acquiert ferme, même après plusieurs délégations. Un flux
emprunté ne se ferme pas sans cession explicite. Java privilégie try-with-resources,
Kotlin use ; run n'assure pas la fermeture. Préserver les erreurs de traitement
et de fermeture selon le contrat, sans catch local pour logger.

## Migrations Liquibase

Avant de modifier le schéma ou une migration, lire le
[pattern Liquibase](docs/development/patterns/liquibase-migrations.md) et le
[skill associé](.agents/skills/liquibase-migrations/SKILL.md).
Chaque répertoire expose son master, qui seul connaît son contenu ; les scopes
domain/tenant et generic/partagé restent séparés si le projet est multi-tenant.
Les migrations appliquées dans un environnement sont immuables ; un master peut
recevoir de nouveaux includes en conservant références et ordre existants.
Préférer les opérations déclaratives XML et un changeset par modification
cohérente. Le rollback porte sur chaque changeset, pas sur tout le livrable.
La version des prochaines modifications évolue selon les déploiements constatés,
sans renommer les versions historiques ni contourner leurs checksums.

## Événements et internationalisation

Pour publier ou écouter un événement Spring, lire le
[pattern événements](docs/development/patterns/jvm-events.md) et le
[skill jvm-events](.agents/skills/jvm-events/SKILL.md). Créer un objet dédié et
nommer la méthode on suivi du nom complet du type : FooEvent donne onFooEvent.
Ne pas supposer un traitement Async ou après commit sans configuration explicite.

Pour les contenus utilisateur produits par le back, appliquer le
[pattern i18n](docs/development/patterns/jvm-i18n.md) et le
[skill jvm-i18n](.agents/skills/jvm-i18n/SKILL.md). Privilégier code stable et
arguments publics vers le client pour traduction. La traduction backend est
réservée aux destinations qui la nécessitent hors du front ; ne pas renvoyer
une phrase dans une langue fixe ni un diagnostic technique brut à l'utilisateur.

## Domaines et packages

Avant de créer ou déplacer un type ou d'ajouter une dépendance Java/Kotlin, lire
le [pattern des packages](docs/development/patterns/jvm-packages.md) et le
[skill jvm-packages](.agents/skills/jvm-packages/SKILL.md). Tous les packages
applicatifs sont anglais et en minuscules sous com.calinfo.nomapplication.
Organiser par domaines métier ou techniques ; chaque sous-ensemble peut reprendre
cette logique, à tout niveau et même hors app, sans multiplier les packages.

Les contrats visibles permettent de comprendre ce que propose un domaine.
Ses détails vont dans impl ; aucun code de production extérieur au périmètre
ne dépend de son contenu, y compris le parent ou un autre impl. Injecter les
interfaces publiques des services cachés. Entités et contrats de lecture restent
hors impl ; les repositories permettant l'écriture sont internes et utilisés
par les services. Privilégier config global sans importer des impl cachés.

Regrouper les marqueurs `Dto` et `Resource<T>` dans le **même package partagé**,
par exemple `common`, avec `DynamicListDto`. Placer les quatre exceptions de base,
dont `BusinessException`, dans un package global comme `common.exception`.
Les représentations et exceptions spécifiques restent dans leur domaine.

Minimiser les dépendances entre domaines pour limiter les connaissances requises
sur les autres packages. Leur nombre et leur direction éclairent le découpage,
sans seuil obligatoire ni déplacement artificiel du couplage dans common.
Adapter les visibilités et les proxys au langage : Kotlin internal porte sur
le module, pas sur un domaine. Les détails et limites sont dans la fiche.

## Persistance et repositories

Avant toute lecture ou écriture métier en base relationnelle, consulter les
[règles des repositories](docs/development/patterns/jvm-repositories.md) et le
[parcours de développement](.agents/skills/jvm-services/SKILL.md). Identifier
ou créer l'entité de référence.

**Règle d'or en développement et en revue** — comprendre la requête en lisant
uniquement le repository. Les paramètres fournissent les valeurs comparées.
Proscrire les fragments de `WHERE`, prédicats, DTO de filtres conditionnels,
motifs de recherche construits par l'appelant et tris variables, y compris
via `Pageable`. Déclarer chaque variante par une méthode explicite. Seuls
le décalage et la taille varient pour la pagination. Les repositories Spring
Data acceptent l'interface `Pageable`. Le service construit une pagination
sans tri et conserve tout adaptateur de décalage exact dans `impl`.

Privilégier les méthodes standard ou dérivées de Spring Data JPA. Justifier
chaque `@Query` par une limite réelle de la dérivation. Le JPQL ou HQL reste
statique, avec des fragments constants lisibles dans le même repository.
Éviter le SQL natif, y compris via JDBC. Documenter toute impossibilité de
faire autrement.
Les lectures renvoient des entités complètes par défaut. Justifier les rares
projections DTO. Exposer `FooReadRepository` en lecture et garder
`FooWriteRepository` sous `impl`, accessible par le service.

## Stéréotype et nom de chaque type

Avant d'écrire une classe, une interface ou un object Java/Kotlin côté back, lire le
[pattern des stéréotypes](docs/development/patterns/jvm-stereotypes.md) et le
[skill associé](.agents/skills/jvm-stereotypes/SKILL.md). Déterminer son rôle réel,
puis choisir le suffixe anglais correspondant. Le rôle spécifique prime sur
l'annotation Spring ; sans rôle pertinent, garder un nom métier précis sans
stéréotype artificiel.

Le suffixe technique Impl est autorisé après le stéréotype pour une classe
implémentant une interface : FooServiceImpl, FooComponentImpl, FooBuilderImpl,
FooFactoryImpl, etc., en Java comme en Kotlin. Le rôle reste Service, Component,
Builder ou Factory. Le couple interface/implémentation est facultatif :
FooService peut être directement une classe concrète si cela respecte les
frontières de packages. Une implémentation cachée consommée de l'extérieur
requiert un contrat public. Ne pas créer une interface ou un fichier Impl
supplémentaire uniquement pour respecter une forme de nom.

Un Converter ne peut pas être une classe injectée, en Java comme en Kotlin.
Ne pas le déclarer comme bean injectable ni l'injecter comme dépendance.

Pour choisir Resource plutôt qu'une composante, déterminer d'abord si l'objet
possède un cycle de vie métier propre dans le SI. Le cas Personne/Adresse du
pattern illustre ce choix contextuel. La présence d'un id, d'une table ou d'une
URL ne suffit pas. Appliquer le marqueur Resource et son identifiant après
ce choix ; une composante n'est Dto que si elle joue un rôle de transfert.

Les noms suivent notamment FooDto, BarResource, FooBarEntity, MyService et
ClientFactory. Identifier qui consomme le contrat HTTP. Pour le front de
l'application, utiliser FooController, FooResource et FooDto, même si Swagger
ou ReDoc documente la route. Réserver ApiDto, ApiResource, ApiController et
ApiService aux contrats publiés pour des applications tierces dont on ne
maîtrise pas les évolutions. Le moteur conserve ses noms métier.
Pour un nouvel écran, ne pas reproduire un ancien nom en `Api` sans contrat
externe identifié. Préserver les contrats existants hors du périmètre demandé.
ApiService est facultatif : le créer seulement pour une responsabilité nécessaire
de cette frontière, comme une orchestration transactionnelle commune non déjà
couverte. Un contrôleur peut appeler directement un Service métier adapté au
cas d'usage ; cela ne change pas automatiquement son stéréotype en ApiService.

Les DTO Java et leurs sous-types concrets utilisent Lombok Getter/Setter, sans
Data, en préservant les accesseurs déjà écrits. Kotlin emploie ses propriétés
natives. Réutiliser ou intégrer les marqueurs Dto et Resource fournis dans le
langage du module ; vérifier leur contrat en cas d'interopérabilité Java/Kotlin.

## Contrôleurs, services et homogénéité

Pour un contrôleur, un service, une opération CRUD, une conversion vers une
entité ou une frontière transactionnelle Java/Kotlin, lire le
[pattern des services](docs/development/patterns/jvm-services.md) et le
[skill jvm-services](.agents/skills/jvm-services/SKILL.md) avant de coder.
Le contrôleur reçoit les entrées typées désérialisées par Spring et délègue au
service : aucune intelligence métier, transaction ou dépendance à un repository.
Le service porte le métier et ses transactions selon les opérations ; il utilise
des Converter de copie de propriétés, sans métier, qu'il instancie sans injection.

Garder des noms homogènes dans tout le projet : create/read/update/delete pour
les opérations applicatives CRUD, init ou init suivi de l'objet selon le choix
retenu, et la même convention d'URL pour les besoins équivalents, par exemple
/users/current puis /foos/current. Conserver les contrats des bibliothèques
comme save/findById de Spring Data. Ne pas rompre les routes publiées ou élargir
la demande à un renommage général pour corriger un écart existant.

## URL, contrats HTTP et listes

Avant de créer ou modifier une route de contrôleur, un verbe/statut HTTP, une
sous-composante ou une liste Java/Kotlin, lire le
[pattern URL et pagination](docs/development/patterns/jvm-rest-api.md) et le
[skill jvm-rest-api](.agents/skills/jvm-rest-api/SKILL.md). Définir les chemins
en anglais, minuscules et tirets, avec une version (/api/v1 recommandé).
**Toujours mettre chaque nom de ressource au pluriel dans les URL**, même
pour un objet unique ou une route imbriquée, par exemple `/api/v1/contacts/{id}`
et `/api/v1/contacts/{contact-id}/addresses/{address-id}`.
Placer la collection dans `@RequestMapping` sur la classe, sauf exception
justifiée. Les méthodes ne précisent que le verbe et le chemin relatif.
Réserver le segment obligatoire `exposed` aux contrats tiers, par exemple
`/api/v1/exposed/foos`. Le front interne utilise `/api/v1/foos`.
Une composante s'accède toujours via son parent ; une ressource autonome possède
ses propres routes. Les relations plusieurs-à-plusieurs utilisent list et ses filtres.

Les opérations list de contrôleur/service retournent toujours DynamicListDto :
data pour le lot, count pour le total filtré et autorisé avant pagination.
start est un décalage exact, limit est positif et borné. Une pagination ordinaire
rend 200, une création 201, une suppression sans corps 204. Suivre la fiche
pour les autres statuts et leurs conditions d'utilisation.

## Exceptions, logs et transactions

Pour créer une exception, traiter un échec ou une alternative, journaliser une
capture ou définir son rollback Java/Kotlin, lire le
[pattern des exceptions](docs/development/patterns/jvm-exceptions.md) et le
[skill jvm-exceptions](.agents/skills/jvm-exceptions/SKILL.md).
Les exceptions personnalisées dérivent d'une des quatre bases RuntimeException,
extensibles : BusinessException, TechnicalException, ErrorException et
ApplicationSecurityException. ErrorException signifie branche normalement
impossible, sans arrêt automatique de l'application. Les erreurs métier portent
des codes stables et paramètres traduisibles ; ne pas coder les messages utilisateur
en français directement dans les services.

Laisser remonter aux handlers centraux, sans try/catch englobant tous les services
ni capture pour logger puis relancer. Une alternative locale réelle ou une
traduction nécessaire du contrat justifie une capture ciblée. À la prise en charge :
DEBUG message+exception ; récupération DEBUG message+exception et WARN message seul ;
ERROR message+exception sans DEBUG redondant. Aucune erreur silencieuse, y compris
scheduler ou Async/Future. Conserver les diagnostics expurgés des secrets.

Chaque classe qui traite une exception écrit avec son propre logger. Proscrire
les services ou utilitaires qui émettent toutes les traces sous le même nom.
Un handler partagé conserve aussi l'origine de la pile pour distinguer les
erreurs de plusieurs classes. La déduplication peut être partagée sans
centraliser l'émission des logs.

Les RuntimeException propagées suivent le rollback Spring par défaut ; un catch
avec alternative ne répare pas une transaction déjà rollback-only. Ne pas ajouter
un noRollbackFor général. Raccorder les erreurs HTTP, sécurité et de fond à leurs
frontières respectives, selon la fiche commune.

## Schedulers

Pour un traitement planifié Java ou Kotlin avec Spring :

1. Lire le [pattern scheduler](docs/development/patterns/java-scheduler.md), puis le [skill associé](.agents/skills/java-scheduler/SKILL.md) avant de modifier le code. La lecture du skill reste demandée même si l'assistant ne l'a pas sélectionné automatiquement.
2. Examiner l'infrastructure réellement présente : scheduling Spring, verrou partagé ShedLock, annotation et interception de supervision, enregistrement distant et relance par événement.
3. Si l'infrastructure est absente, intégrer le code, le SQL et la configuration livrés avec le skill en les adaptant au langage du module, selon le [guide du premier scheduler](.agents/skills/java-scheduler/references/first-scheduler.md). Le code nécessaire est embarqué dans ce dépôt : ne pas demander un autre projet ou une bibliothèque applicative privée pour le retrouver. Si l'infrastructure est complète, la réutiliser. Si elle est partielle, compléter les éléments manquants sans dupliquer ceux qui existent.
4. Appliquer les trois annotations du pattern : `@HealthcheckScheduler`, `@SchedulerLock` et `@Scheduled`. Le suivi d'exécution ne remplace pas le verrou partagé entre instances.
5. Vérifier les comportements concernés, notamment le passage par les proxys Spring, le verrouillage et le chemin de relance. Consulter la fiche pour les validations adaptées au changement.
6. Une relance par URL publie un événement dont le listener appelle exactement la méthode annotée `@Scheduled` du bean scheduler injecté, portant également `@SchedulerLock` et `@HealthcheckScheduler`. Elle conserve ainsi le même verrou que le déclenchement périodique.
7. Le premier geste du scheduler est un log INFO de début ; sa sortie est tracée par un log INFO de fin dans `finally`, avec le même identifiant unique d'exécution, y compris sur erreur.
8. Le scheduler reste hors transaction : aucune annotation transactionnelle sur sa classe ou sa méthode, ni transaction héritée de son appelant. Les transactions métier passent par un bean de service intermédiaire injecté.

Les fiches constituent la référence technique commune. Les skills décrivent la procédure pour les appliquer ; ne pas maintenir une seconde copie divergente des mêmes règles dans les consignes d'un assistant.

## Pool des schedulers

Lorsqu'une application comporte des schedulers, créer ou réutiliser un
`ThreadPoolTaskScheduler` explicitement configuré avec un nombre de threads borné.
Le développeur ajuste sa capacité aux ressources et à la charge de l'application.

## Tâches asynchrones

Pour une tâche asynchrone Java ou Kotlin avec Spring, lire le
[pattern asynchrone](docs/development/patterns/java-async.md) et le
[skill java-async](.agents/skills/java-async/SKILL.md) avant de coder. La forme
attendue est une méthode publique `@Async` retournant `Future<Boolean>` et nommée
`onXXX(...)` : `public Future<Boolean> onXXX(...)` en Java et
`fun onXXX(...): Future<Boolean>` en Kotlin. Définir ou réutiliser son `ThreadPoolTaskExecutor` ; le développeur
en ajuste les limites de threads et de file d'attente selon son application.
