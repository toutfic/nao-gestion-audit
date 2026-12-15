# Pattern : exceptions, logs et transactions Java/Kotlin

## Laisser remonter vers la frontière responsable

Le traitement habituel consiste à lever l'exception puis à laisser la gestion
centralisée la prendre en charge. Ne pas entourer systématiquement les méthodes
de service d'un try/catch, ni capturer à chaque couche pour logger puis relancer.
Un catch local se justifie par une véritable alternative, une compensation ou
une traduction nécessaire du contrat d'erreur, avec la cause conservée.

Pour HTTP, utiliser les ExceptionHandler dans des ControllerAdvice ou
RestControllerAdvice partagés. Ils traduisent les erreurs et journalisent leur
prise en charge ; le contrôleur reste un passe-plat et le service porte le métier.
Ne pas réimplémenter un handler dans chaque contrôleur ou service.
Référence : [gestion centralisée Spring MVC](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-advice.html).

La centralisation couvre chaque point d'entrée : HTTP, sécurité, scheduling et
tâches asynchrones. Un advice HTTP n'est pas un gestionnaire universel des
threads de fond. **Aucune exception ne doit disparaître silencieusement.**

## Quatre bases RuntimeException, extensibles

Les exceptions personnalisées de l'application héritent de l'une des quatre
bases ci-dessous, directement ou par une spécialisation. Chaque base hérite
de RuntimeException ; il est autorisé de créer autant de sous-types pertinents
que le domaine en nécessite. Ne pas limiter le projet à quatre classes concrètes.

| Base fournie | Responsabilité et prise en charge |
| --- | --- |
| BusinessException | Erreur métier avec un code stable et des paramètres de traduction ; réponse compréhensible permettant à l'utilisateur d'agir. |
| TechnicalException | Problème technique, journalisé en WARN avec DEBUG si une alternative est prise en charge, ou en ERROR si l'échec est remonté. |
| ErrorException | Branche normalement impossible selon les garanties et la logique du code ; ERROR avec exception complète, sans arrêt automatique de l'application. |
| ApplicationSecurityException | Problème de sécurité lié notamment aux autorisations, avec un code traduisible et une traduction conforme au contrat HTTP/sécurité. |

ApplicationSecurityException distingue le contrat du projet des exceptions
homonymes du JDK ou de Spring Security. Les classes de bibliothèques restent
celles de leur bibliothèque ; les traduire à une frontière utile si nécessaire,
sans ajouter un catch autour de chaque appel technique. Ne pas employer une
exception JDK générique à la place d'une erreur métier codée.

Rechercher les quatre bases avant d'en créer une. Les regrouper dans un
**package technique partagé, hors de `impl`**, par exemple
`com.calinfo.myapp.common.exception`. Cette règle s'applique dès le premier
usage de `BusinessException` afin que les autres domaines puissent la réutiliser
sans dépendre de celui qui l'a introduite.

Placer chaque spécialisation dans le domaine qui en définit le sens. Ainsi,
`FooNotFoundException` et `FooValidationException` appartiennent à `foo` et
héritent de la même `BusinessException` partagée. Les quatre familles suivent
ce principe. Les contrats sont visibles hors de `impl`. Les handlers et les
implémentations de traitement restent internes selon le
[pattern des packages](jvm-packages.md).

En Java, les bases ne sont pas final. En Kotlin, elles sont **open** pour
permettre les sous-classes ; elles restent des RuntimeException, même si Kotlin
n'impose pas les déclarations d'exceptions checked. Ce sont des objets d'erreur,
pas des beans injectés. Le suffixe des sous-types reste Exception selon les
[stéréotypes](jvm-stereotypes.md).

## ErrorException : une branche supposée impossible

ErrorException signale une violation des garanties attendues. Elle ne
signifie ni arrêt global de l'instance ni simple erreur technique courante.
Consigner la garantie qui rend normalement la branche inaccessible.

Exemple : une méthode déclare IOException, mais les garanties précises de l'usage
font que ce cas ne devrait jamais arriver. La capture locale peut la traduire
en ErrorException avec sa cause, puis la laisser remonter au handler central.
Une IOException réellement possible reste une erreur technique à traiter selon
son contrat. Ne pas classer toutes les IOException dans ErrorException.

Une traduction qui relaie immédiatement l'erreur ne multiplie pas les logs
locaux ; la frontière responsable réalise la journalisation finale.
ErrorException est une RuntimeException du projet, distincte de java.lang.Error.
Ne pas ajouter de catch Throwable généralisé pour capturer les erreurs de la JVM.

## Codes et messages utilisateur

Une erreur métier porte un **code stable**, par exemple foo.not-found, et des
paramètres tels que l'identifiant nécessaire au message. Conserver ce code dans
les sous-types ; ne pas construire une phrase française directement dans le
service ni traduire dans le constructeur de l'exception.

Pour le front de l'application, le handler renvoie `ErrorDto` avec **code et
arguments**. Le client traduit selon sa langue. Ce DTO implémente le marqueur
`Dto` du même package partagé que `Resource<T>`, par exemple `common`.

Réserver `ErrorApiDto` au contrat publié pour des applications tierces dont
on ne maîtrise pas les évolutions, sur des routes comportant le segment
`/exposed/`. Le préfixe `/api/` et la présence de Swagger ou de ReDoc ne
suffisent pas à établir ce contrat. Si les deux usages coexistent, limiter
l'adaptation du handler aux contrôleurs externes et conserver `ErrorDto`
pour le front interne.

Dans les deux cas, la réponse ne contient ni message traduit par défaut, ni
Throwable, ni cause, ni stack trace. Seuls les scalaires JSON destinés à
l'utilisateur sont conservés. Les objets non admissibles sont neutralisés en
null à leur position sans appeler leur toString.
Les diagnostics techniques ne deviennent pas des paramètres d'affichage.

Les catalogues anglais/français/espagnol des exceptions et de Foo sont des
exemples à adapter au moteur i18n du client, avec les mêmes codes et positions
de paramètres. Ils ne sont pas chargés pour traduire automatiquement HTTP.
Le [pattern i18n](jvm-i18n.md) décrit le rendu client, les copies défensives et
les limites de protection des données déjà contenues dans une chaîne.

Une traduction backend reste possible pour un courriel, document ou autre canal
sans front : employer le service de messages adapté avec la langue explicite du
destinataire et un repli défini. La configuration MessageSource et ses catalogues
sont alors optionnels, selon ce besoin, pas des prérequis des handlers HTTP.

Le GlobalExceptionHandler fourni traite par défaut le métier en 400, la sécurité
applicative en 403 et les erreurs techniques/inattendues en 500. Un handler de
domaine peut préciser un statut, comme FooNotFoundException en 404, avec une
priorité explicite avant le fallback global. Les erreurs de liaison Spring
conservent leur statut protocolaire, notamment 400, 405 ou 415 : ne pas convertir
toute exception en 400 ou en 500. Les corps et statuts restent alignés sur le
[pattern HTTP](jvm-rest-api.md).

Les erreurs d'authentification et d'accès interceptées dans les filtres Spring
Security suivent ses points de traitement existants : AuthenticationEntryPoint
pour l'authentification et AccessDeniedHandler pour l'accès refusé. Raccorder
ces points au même contrat utilisateur et à la même politique de logs. Le modèle
403 ne prétend pas remplacer la sécurité ni fabriquer un challenge 401 universel.
Conserver WWW-Authenticate adapté au mécanisme réel pour les réponses 401.
Référence : [architecture et traitement des erreurs Spring Security](https://docs.spring.io/spring-security/reference/servlet/architecture.html).

Le fallback commun laisse aussi remonter les exceptions Spring Security venues
de la sécurité de méthode, sans les reclasser en 500. Les exceptions existantes
annotées ResponseStatus conservent leur contrat via les resolvers Spring.

## Journaliser une fois à la prise en charge

Les [traces DEBUG de décision](jvm-logging.md) expliquent le parcours normal,
les validations, les refus et les alternatives avant toute gestion d'erreur.
Elles ne contiennent pas de pile. Les règles suivantes s'appliquent au moment
où une classe prend en charge l'exception elle-même.

La stack trace doit être disponible en DEBUG, **sauf lorsqu'elle est déjà
journalisée en ERROR**. Les règles précises sont :

| Situation | Logs attendus |
| --- | --- |
| Exception prise en charge normalement, par exemple rejet métier traduit pour l'utilisateur | DEBUG avec message et exception complète. |
| Traitement alternatif réel | DEBUG avec message et exception complète, plus WARN avec le message seul. |
| Échec journalisé en ERROR | ERROR avec message et exception complète ; aucun DEBUG supplémentaire. |

### Garder la classe émettrice identifiable

Conserver les handlers centralisés. **Chaque classe qui prend en charge une
exception écrit elle-même avec son propre logger.** Un service générique qui
émet toutes les traces sous son propre nom empêche de filtrer une classe sans
perdre les événements des autres. Cette règle vaut aussi pour les utilitaires,
les reprises locales, la sécurité, les schedulers et les tâches asynchrones.

- Si une méthode récupère réellement d'une erreur, sa classe écrit le DEBUG
  puis le WARN. Si elle laisse remonter, ne pas introduire de capture pour
  journaliser au point de levée.
- En Java et en Kotlin, annoter systématiquement la classe qui journalise
  avec `@Slf4j`. Utiliser directement `log`, sans champ déclaré manuellement.
  Le [guide de compilation](../kotlin-spring.md#loggers-java-et-kotlin)
  précise les prérequis. La catégorie reste celle de la classe annotée,
  y compris en présence d'un proxy Spring.
- Pour distinguer deux origines dans un même handler, conserver le Throwable
  et un repère filtrable. Les modèles ajoutent `[exceptionOrigin=…]` dans le
  message serveur. `ExceptionOriginResolver` lit la première classe de la pile
  reçue, ou renvoie `unknown` si elle est vide. Ce repère peut désigner le
  lieu de construction d'une enveloppe. La chaîne des causes reste la référence
  pour comprendre l'échec. Ne jamais transmettre ce diagnostic au client.

Par exemple, si `InvoiceService` et `ContactService` construisent chacun une
exception traitée par `GlobalExceptionHandler`, filtrer sur `exceptionOrigin`
pour écarter uniquement la première origine. Filtrer sur le logger du handler
écarterait les deux. Quand le collecteur indexe déjà cette information, garder
le champ équivalent du projet sans imposer de bibliothèque particulière.

### Exemple de reprise locale

Après avoir choisi un repli réel, journaliser dans la classe qui l'applique.
Dans les deux exemples, `@Slf4j` sur la classe fournit `log` et `failure`
est l'exception interceptée. Le WARN reste dépourvu de pile.

```java
// Le cache permet de poursuivre, la cause détaillée reste disponible en DEBUG.
String message = "Catalogue indisponible, utilisation du cache.";
log.debug(message, failure);
log.warn(message);
```

```kotlin
// Le cache permet de poursuivre, la cause détaillée reste disponible en DEBUG.
val message = "Catalogue indisponible, utilisation du cache."
log.debug(message, failure)
log.warn(message)
```

Ne pas perdre une exception dans un catch vide, un simple println ou un retour
false générique. Éviter les répétitions entre service, contrôleur et handler.

Une capture de récupération précise le traitement choisi et sa cohérence. Si
l'alternative échoue à son tour, laisser remonter l'échec avec son contexte ;
ne pas annoncer une réussite ni masquer la cause initiale.

Les traces ne doivent pas révéler de clés, tokens, mots de passe ou valeurs
sensibles, même en DEBUG. À une frontière SDK dont les exceptions contiennent
des URL ou headers secrets, produire un diagnostic expurgé avant journalisation.
Documenter ce qui est expurgé en conservant les informations de parcours utiles.
Le kit healthcheck possède cette contrainte particulière ; ses reprises utilisent
la même politique DEBUG/WARN avec des diagnostics expurgés, jamais les messages
HTTP/SQL bruts. Ce besoin ne justifie pas de supprimer les causes sans contexte
dans toutes les exceptions ordinaires du domaine.

### Éviter les doublons entre traitements

Dans les modèles, le composant partagé `ExceptionReportRegistry` assure
uniquement la déduplication. Il ne possède aucun logger et ne reçoit aucun
message. Avant un ERROR activé, la classe responsable appelle `claimFailure`
puis écrit elle-même si elle obtient la réservation. Pour un diagnostic
susceptible de suivre un ERROR, vérifier `isUnreported` sans réserver.
Le registre ne garantit pas la livraison de l'événement par le collecteur.

La comparaison porte sur l'identité du Throwable et de ses causes, avec des
références faibles. Un même échec remonté d'un Future vers HTTP est ainsi
tracé une fois dans le même processus. Deux exceptions indépendantes de même
message restent distinctes. Les prises en charge DEBUG/WARN ne bloquent pas
une escalade en ERROR.

## Schedulers et tâches asynchrones observables

Les méthodes métier de scheduler restent sans catch englobant pour logger.
Configurer le ThreadPoolTaskScheduler avec un **ErrorHandler central** : le
modèle SchedulerErrorHandler journalise l'échec en ERROR après sa remontée.
Il n'annonce pas le succès du traitement et ne relance pas l'exception depuis
ce handler de tâche répétée, pour permettre les déclenchements suivants.
La transaction métier a déjà suivi sa propre frontière avant cette prise en
charge ; ce handler ne rétablit pas une transaction annulée.

Depuis config global, injecter l'interface Spring ErrorHandler avec
`@Qualifier("schedulerErrorHandler")`, puis appeler setErrorHandler sur le pool
existant ; ne pas importer l'implémentation cachée. Réutiliser son nombre de
threads borné et les règles de dimensionnement du développeur. Une relance HTTP
synchrone emprunte quant à elle le chemin d'erreur HTTP ; éviter d'ajouter une
seconde journalisation dans le listener ou le scheduler.
Référence : [ErrorHandler du ThreadPoolTaskScheduler](https://docs.spring.io/spring-framework/docs/6.1.14/javadoc-api/org/springframework/scheduling/concurrent/ThreadPoolTaskScheduler.html#setErrorHandler(org.springframework.util.ErrorHandler)).

Une méthode Async avec Future ne passe pas par AsyncUncaughtExceptionHandler
comme une méthode void. **Un Future ignoré ne suffit donc pas à rendre son
échec visible.** Les modèles Async appellent BackgroundExecutionService dans
le corps exécuté par le worker. Ce service central exécute le Callable sur le
même thread, journalise tout échec en ERROR, puis le propage vers le Future.
Il ne crée pas de thread et ne change pas le retour Future<Boolean> ni le pool.
Une interruption est retransmise en restaurant le drapeau du thread.

L'appelant continue à suivre le résultat quand le cas d'usage le nécessite.
Un échec de soumission au pool survient avant le corps Async : il remonte par
le chemin de l'appelant et doit lui aussi être pris en charge. Ne pas l'assimiler
à un résultat métier false. Éviter une seconde couche de journalisation pour le
même échec déjà traité à la frontière de fond.
Référence : [exceptions et Future avec Spring Async](https://docs.spring.io/spring-framework/reference/integration/scheduling.html#scheduling-annotation-support-async-exception-management).

## Transactions et traitements alternatifs

Les quatre bases héritent de RuntimeException : lorsqu'une de leurs instances
quitte la méthode transactionnelle proxifiée, conserver le rollback Spring par
défaut. Le handler HTTP intervient ensuite ; il ne choisit pas de valider une
transaction déjà annulée. Ne pas ajouter un noRollbackFor général pour conserver
les données malgré une erreur remontée.

Si une exception est traitée localement et qu'une alternative valable réussit,
la poursuite peut conserver la transaction **si elle reste utilisable et si
l'ensemble respecte les invariants métier**. Tester ce résultat plutôt que
supposer que le catch empêche tout rollback. Une opération interne REQUIRED,
JPA ou le pilote peut déjà avoir marqué la transaction rollback-only : le catch
ne retire pas cette marque et le commit peut encore échouer.

Concevoir alors les frontières nécessaires au cas d'usage, sans appliquer
automatiquement REQUIRES_NEW ou noRollbackFor à toutes les méthodes. L'opération
échouée et l'alternative peuvent demander des unités de travail distinctes ;
ne pas valider des écritures partielles par accident. Les schedulers restent
hors transaction, leurs services intermédiaires portant les unités métier.
Références : [rollback par défaut](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html)
et [participation REQUIRED et rollback-only](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/tx-propagation.html).

## Vérifier l'intégration

Les [modèles Java/Kotlin](../../../.agents/skills/jvm-exceptions/SKILL.md#modèles)
fournissent les bases, logs et frontières. Réutiliser les composants compatibles
déjà présents, sans multiplier les advice concurrents. Compiler les variantes
du module et vérifier les sous-classes, causes, codes et langues ; les statuts et
corps HTTP ; les niveaux de logs et la présence du Throwable ; les échecs de fond
même si le Future n'est pas observé immédiatement ; et les scénarios de rollback
et d'alternative. ErrorException ne doit pas arrêter l'instance en test.
