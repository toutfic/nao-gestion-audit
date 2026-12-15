# Intégrer le premier scheduler avec le code embarqué

## Ce qui est livré

Le [kit healthcheck](../assets/healthcheck-support/pom.xml) contient de vraies
sources Java, un schéma SQL, un exemple de configuration et des tests. Il est
autonome vis-à-vis de tout autre projet applicatif. Le serveur de supervision
reste un service externe configurable, comme tout serveur auquel l'application
envoie ses notifications.

Cette implémentation de référence Java/JVM définit aussi le contrat du pattern
Kotlin. Utiliser les modèles Kotlin pour le code du module Kotlin. Réutiliser
une infrastructure JVM déjà compatible ; pour une installation native Kotlin,
adapter les sources embarquées selon les
[règles de portage](../../../../docs/development/kotlin-spring.md), sans imposer
un nouveau module Java ni rechercher une bibliothèque privée.

Le code est sous le package générique **dev.devopsteam.healthcheck** dans son
banc autonome. Pour une nouvelle intégration, adapter les sources sous
**com.calinfo.nomapplication** selon le
[pattern des packages](../../../../docs/development/patterns/jvm-packages.md).
Le namespace et le regroupement du banc ne constituent pas le découpage cible.
Il ne faut pas demander une bibliothèque privée pour le faire fonctionner.

### Carte de placement dans le projet cible

| Élément | Placement et frontière |
| --- | --- |
| HealthcheckScheduler, HealthcheckEvent, SchedulerExecutionTrace, HealthcheckService | Contrats ou fonctions utiles aux autres domaines, par exemple common.healthcheck hors impl. |
| Client HTTP concret, registre JDBC, manager, aspect et assemblage interne | common.healthcheck.impl ; les consommateurs extérieurs ne nomment pas ces classes. |
| HealthcheckExceptionLogUtils | Fonction technique accessible hors impl si les paramètres publics dans config l'utilisent ; aucun import vers un impl extérieur. |
| HealthcheckClient, RemoteHealthcheck, PingPhase | Même côté de la frontière : dans impl s'ils sont purement internes ; si le contrat client doit être public, tous les types de ses signatures le sont aussi. |
| Paramètres, scheduling, ShedLock et pools partagés | config global, avec classes et contrats visibles nécessaires. |
| Scheduler métier | Cas par cas : impl pour un mécanisme interne ; hors impl si son rôle périodique aide à comprendre la fonctionnalité du package. |
| Listener appelant directement le scheduler | Même périmètre impl si le scheduler est caché ; un autre package autorisé est possible si le scheduler est visible. |

Le contrôleur technique appartient au domaine healthcheck et utilise ses contrats ;
un déplacement ne change pas à lui seul son URL, son rôle ni la relance existante.
Adapter ensemble déclarations package, imports, chemins et tests. Garder les
attributions du code. Cette carte vaut aussi lors du portage Kotlin.

## 1. Intégrer les sources et les dépendances

1. Lire [le plan du code](implementation.md), puis les classes du kit.
2. Copier et adapter les sources de
   [src/main/java/dev/devopsteam/healthcheck](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckConfiguration.java)
   dans les sources principales du projet cible, dans le langage du module.
   En Kotlin, suivre le guide de portage référencé ci-dessus. Remplacer les packages et
   imports ensemble selon la carte ci-dessus ; ne pas conserver le namespace
   du banc comme nouveau package applicatif.
3. Fusionner les dépendances standard du [POM de vérification](../assets/healthcheck-support/pom.xml) :
   Spring Web, AOP, JDBC, ShedLock Spring et son provider JDBC, ainsi que
   Lombok à la compilation. Vérifier la [génération de `log` par `@Slf4j`](../../../../docs/development/kotlin-spring.md#loggers-java-et-kotlin)
   dans le langage cible. Réutiliser les dépendances déjà présentes et
   garder des versions cohérentes avec le dépôt.
4. Adapter les tests aux outils de celui-ci et à une base de test locale.

Le POM embarqué compile le kit avec Java 17, Spring Boot 3.3.5 et ShedLock 5.13.0.
Il sert à vérifier cette base technique, sans recommander ces versions comme
les dernières disponibles. Il ne faut ni remplacer le POM cible par ce POM,
ni ajouter une dépendance vers le nom Maven du kit, ni publier un JAR privé.

Pour Spring Boot 2, adapter notamment Jakarta Servlet vers javax.servlet et
vérifier les API Java/Spring/ShedLock compatibles. Ne pas annoncer la compatibilité
d'une autre combinaison sans compilation et tests.

## 2. Créer les migrations dans le projet cible

Le [SQL embarqué](../assets/healthcheck-support/src/main/resources/db/healthcheck-schema.sql)
définit deux tables :

- **shedlock** coordonne les instances avec un nom de verrou unique et ses dates ;
- **scheduler_healthcheck** conserve durablement le couple nom de job / UUID distant.

Le SQL est un point de départ PostgreSQL/H2 ; l'intégrer à l'outil de migrations
du projet et adapter les types au dialecte utilisé. Il n'est pas exécuté
automatiquement par le kit. Réutiliser une table ShedLock déjà intégrée.

Les instances utilisent la même base de coordination, avec un DataSource explicite
si l'application en possède plusieurs. Le mapping persiste au redémarrage.
Documenter en français pourquoi ces tables sont partagées et conserver leurs
contraintes d'unicité. Les noms de jobs ne dépassent pas 64 caractères dans ce
schéma ; éviter le nom interne réservé à l'enregistrement.

Si le projet utilise Liquibase, suivre le
[pattern migrations](../../../../docs/development/patterns/liquibase-migrations.md).
Le SQL embarqué décrit le contrat du banc : porter les tables, PK et contraintes
en opérations XML déclaratives, plutôt qu'envelopper ce SQL par commodité.
Placer chaque modification cohérente dans la bonne version et le bon périmètre,
avec son rollback par changeset. Déterminer le partage réel des tables de verrou
et de supervision avant de choisir domain ou generic ; les instances qui doivent
se coordonner doivent conserver le même stockage de verrou.

## 3. Activer la configuration locale

Réutiliser l'application Spring Boot existante, de préférence située à
com.calinfo.nomapplication. Vérifier séparément la découverte des composants,
des entités et des repositories. Un scan de composants élargi n'étend pas
automatiquement les deux autres. Ne pas créer une seconde application Boot.

Placer les activations et pools partagés dans config. Le HealthcheckConfiguration
du banc construit des classes concrètes : adapter cet assemblage à l'intérieur
du même healthcheck.impl que les détails qu'il nomme, et le découvrir par scan.
La configuration globale peut fournir les paramètres publics ; elle n'importe
ni n'instancie les classes cachées. Préserver les conditions d'activation et les
contrats de remplacement des beans, sans garder deux configurations concurrentes.

En Java comme en Kotlin, le service consommé s'injecte par son interface publique.
L'assemblage local peut nommer ses propres types internes ; ne pas utiliser un
Import depuis un package extérieur pour contourner la frontière impl.

La configuration fournit scheduling, ordre des aspects et provider JDBC.
Réutiliser le LockProvider ou le HealthcheckService déjà fournis par le projet.
Si le dépôt active déjà ShedLock, fusionner sa configuration en conservant
l'ordre explicite du verrou avant la supervision, puis tester ce chemin.
Créer ou réutiliser un ThreadPoolTaskScheduler avec une capacité bornée. Le
développeur règle cette capacité selon les ressources et la charge de son
application.

Raccorder au pool le ErrorHandler du
[pattern exceptions](../../../../docs/development/patterns/jvm-exceptions.md),
injecté par son interface Spring avec le qualificatif schedulerErrorHandler.
Réutiliser la gestion compatible déjà présente et éviter une seconde capture
dans chaque job. Les captures de reprise de l'infrastructure utilisent DEBUG
avec diagnostic expurgé et WARN sans stack ; ne pas réintroduire les données
secrètes des messages HTTP/SQL bruts, même dans les causes.

Fusionner [la configuration d'exemple](../assets/healthcheck-support/examples/application-example.yml)
avec celle du projet. Les paramètres sont :

| Clé sous devops.healthcheck | Rôle |
| --- | --- |
| enabled | Active la supervision, l'enregistrement et la relance ; désactivé par défaut. |
| base-url | Racine du serveur distant, pour son API et ses pings. |
| public-base-url | Racine publique de cette application, pour construire sa propre URL de relance. |
| api-key | Clé de gestion injectée par le mécanisme de secrets du projet. |
| names | Valeurs des identifiants actifs définis dans HealthcheckValue. |
| connect-timeout / read-timeout | Bornes des appels réseau. |
| retry-delay | Cadence de reprise et de réconciliation du catalogue distant. |
| registration-lock-at-most-for | Durée maximale du verrou d'enregistrement partagé. |
| launch-role | Rôle Servlet autorisé à relancer, SCHEDULER_ADMIN par défaut. |

### Variables d'environnement du projet cible

Les variables ci-dessous sont définies dans **l'environnement d'exécution du
projet cible** : configuration de lancement de l'IDE, variables du conteneur ou
du déploiement, selon ses outils. La clé est fournie par son mécanisme de secrets.
Le fichier application.yml de ce projet reprend les correspondances de l'exemple
embarqué ; le code Java de support ne contient aucune URL ni clé d'environnement.

| Variable d'environnement | Propriété alimentée | Valeur par défaut et exigence |
| --- | --- | --- |
| HEALTHCHECK_ENABLED | devops.healthcheck.enabled | false par défaut ; true active la supervision. |
| HEALTHCHECK_BASE_URL | devops.healthcheck.base-url | Vide par défaut ; racine du serveur de supervision requise à l'activation. |
| HEALTHCHECK_API_KEY | devops.healthcheck.api-key | Vide par défaut ; clé de gestion requise à l'activation. |
| APPLICATION_PUBLIC_BASE_URL | devops.healthcheck.public-base-url | Vide par défaut ; racine publique de l'application requise à l'activation pour construire le lien de relance. |

L'exemple utilise explicitement ces noms dans ses expressions de configuration ;
il doit être fusionné dans la configuration chargée par le projet. Il n'est pas
chargé automatiquement depuis le dossier du skill. Ces variables ne remplacent
pas le catalogue des jobs ni les paramètres de cadence propres au projet.

Avec HEALTHCHECK_ENABLED à false, l'aspect healthcheck, l'enregistrement distant
et l'endpoint de relance sont désactivés. **La planification Scheduled et les
verrous ShedLock restent actifs** : ce drapeau ne désactive pas les traitements
métier. À true, le démarrage valide les URL et la clé requises. Le changement
de ces variables est pris en compte au démarrage de l'application ; le kit ne
fournit pas de rechargement de configuration à chaud.

Ne pas afficher les valeurs des variables d'environnement ni les clés. Les
variables nommées dans l'exemple sont des points d'injection, pas des valeurs
à retrouver dans un autre projet. Documenter leurs noms dans les consignes de
déploiement de la cible sans y recopier les secrets. Ne pas activer un environnement réel pour
valider le développement. Vérifier l'impact d'une activation sur les jobs existants.

## 4. Raccorder le premier job

Adapter les modèles du langage du module :

| Composant | Java | Kotlin |
| --- | --- | --- |
| Identifiants | [HealthcheckValue](../assets/HealthcheckValue.java.template) | [HealthcheckValue](../assets/HealthcheckValue.kt.template) |
| Scheduler | [Scheduler](../assets/Scheduler.java.template) | [Scheduler](../assets/Scheduler.kt.template) |
| Listener | [HealthcheckListener](../assets/HealthcheckListener.java.template) | [HealthcheckListener](../assets/HealthcheckListener.kt.template) |
| Service transactionnel si nécessaire | [TransactionalService](../assets/TransactionalService.java.template) | [TransactionalService](../assets/TransactionalService.kt.template) |

La valeur constante est la même dans les annotations, le catalogue configuré
et le listener. Définir cadence, fuseau et durée de verrou selon le métier.
Le listener appelle le bean injecté, qui conserve le verrou et la supervision.

Le scheduler commence par un log INFO de début et se termine par un log INFO
dans finally, avec le même identifiant unique par invocation. Le helper embarqué
SchedulerExecutionTrace gère cette corrélation et le nettoyage du contexte,
indépendamment de l'activation du healthcheck. Conserver le finally même lorsque
le métier lève une exception ; « Fin » n'indique pas forcément une réussite.

En Java comme en Kotlin, le scheduler, sa classe et son héritage ne portent aucune annotation
transactionnelle. Le listener et les appelants restent hors transaction ; le
garde du modèle refuse une transaction déjà active. Si une transaction métier
est nécessaire, adapter le
[service intermédiaire](../assets/TransactionalService.java.template) et
l'injecter dans le scheduler. La transaction commence dans ce bean distinct,
avec le transaction manager et la gestion transactionnelle du projet cible.

Le registre JDBC fourni lit son catalogue depuis la configuration. Si le projet
fournit déjà une autre implémentation de HealthcheckService, l'enrichir à son
point d'extension habituel, sans maintenir deux catalogues concurrents.

## 5. Relance et protocole

Le contrôleur livré expose **GET /healthchecks/{uuid}/launch**, résout le nom
dans le registre, puis publie HealthcheckEvent. Il exige un principal authentifié
et le rôle configuré via l'API Servlet. Raccorder ce rôle à la sécurité du projet ;
un UUID seul ne permet pas la relance. Le contrôleur renvoie 401/403 si les droits
manquent, 404 si le mapping est inconnu et 204 après publication de l'événement.

Le listener appelle **exactement la méthode portant Scheduled, SchedulerLock et
HealthcheckScheduler**, sur le bean scheduler injecté. Il ne lance ni le service
métier directement, ni un autre point d'entrée. Le même verrou couvre ainsi la
planification et le clic dans le monitoring : tant qu'il est détenu et valide,
ShedLock ignore cette tentative concurrente. Un 204 confirme la publication de
l'événement et ne promet pas qu'une exécution a démarré si le verrou était occupé.

Le client livré appelle l'API de gestion du serveur de supervision sous
**/api/v1/checks/**, puis les pings **/ping/{uuid}/start**, **/ping/{uuid}** et
**/ping/{uuid}/fail**. Le ping sans suffixe marque la fin réussie ; ce mécanisme
ne stoppe pas un processus en cours. Vérifier ce protocole avec le serveur cible.

Le manager crée ou retrouve les checks, persiste les UUID et ajoute leur lien de
relance à la description sans supprimer les notes opérateur. Son enregistrement
est coordonné entre instances et repris périodiquement après panne. Ce traitement
interne utilise un verrou programmatique ; il n'est pas supervisé par lui-même,
afin de ne pas dépendre d'un check qu'il est précisément en train de créer.

## 6. Vérifier et poursuivre

Depuis le dossier du kit, exécuter **mvn test**. Ses tests utilisent une base
locale et des échanges HTTP simulés. Après intégration, exécuter les mêmes
invariants dans le projet cible : [vérifications du pattern](../../../../docs/development/patterns/java-scheduler.md#vérifications-utiles).

Pour les schedulers suivants, conserver l'infrastructure ; ajouter uniquement
l'identifiant, les trois annotations, la valeur au catalogue et le routage du
listener. Ne pas réinstaller les sources pour chaque traitement.
