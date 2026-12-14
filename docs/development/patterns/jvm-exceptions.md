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

Par exemple, FooNotFoundException et FooValidationException spécialisent
BusinessException. D'autres domaines peuvent définir leurs propres exceptions
métier, techniques ou de sécurité, et spécialiser ErrorException lorsqu'un type
précis apporte une information utile. Les contrats sont visibles hors impl ;
les handlers et implémentations de traitement restent internes selon le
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

Les modèles envoient **code et arguments** au client, qui traduit selon sa langue.
ErrorApiDto n'expose pas de message traduit par défaut, de Throwable, de cause
ou de stack trace. Les valeurs sont destinées à l'utilisateur et limitées au
contrat public : les scalaires JSON sont conservés, les objets non admissibles
sont neutralisés en null à leur position sans appeler leur toString.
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

La stack trace doit être disponible en DEBUG, **sauf lorsqu'elle est déjà
journalisée en ERROR**. Les règles précises sont :

| Situation | Logs attendus |
| --- | --- |
| Exception prise en charge normalement, par exemple rejet métier traduit pour l'utilisateur | DEBUG avec message et exception complète. |
| Traitement alternatif réel | DEBUG avec message et exception complète, plus WARN avec le message seul. |
| Échec journalisé en ERROR | ERROR avec message et exception complète ; aucun DEBUG supplémentaire. |

ExceptionLogService centralise ces trois formes via handled, recovered et failed.
Il ne transforme pas une erreur, ne décide pas de rollback et ne lance pas une
seconde tentative. Le composant responsable décide du traitement et utilise la
forme correspondante. Un WARN ne contient jamais la stack trace dans ce pattern.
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

Le service de logs retient les échecs déjà tracés en ERROR par identité du
Throwable et de ses causes, avec des références faibles. Une remontée du même
échec depuis un Future vers HTTP n'ajoute ainsi pas une seconde trace. Ce n'est
pas une fusion par texte : deux exceptions distinctes de même message restent
deux échecs. Les prises en charge DEBUG/WARN ne bloquent pas une escalade en ERROR.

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
