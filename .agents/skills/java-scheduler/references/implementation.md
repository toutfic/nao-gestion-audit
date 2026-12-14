# Plan du code healthcheck embarqué

## Localisation et responsabilité

Le [kit](../assets/healthcheck-support/pom.xml) est un ensemble de sources
intégrables, compilables indépendamment. Il ne demande aucun autre dépôt
applicatif. Le package générique **dev.devopsteam.healthcheck** appartient au
banc autonome. L'intégration cible adapte le code sous com.calinfo.nomapplication,
avec contrats visibles, détails impl et configuration selon la
[carte de placement](first-scheduler.md#carte-de-placement-dans-le-projet-cible).
Le banc n'impose pas un package plat à l'application.

Les contrats de cette infrastructure JVM valent aussi pour Kotlin. Utiliser les
modèles Kotlin pour les points d'entrée et suivre les
[règles d'adaptation](../../../../docs/development/kotlin-spring.md) si le module
doit intégrer l'infrastructure en Kotlin. Les classes ci-dessous sont les sources
de référence complètes ; elles ne constituent pas une dépendance applicative privée.

Sources dans **assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/** :

| Classe | Responsabilité et frontière |
| --- | --- |
| [HealthcheckScheduler](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckScheduler.java) | Annotation runtime portant le nom du job ; ne connaît pas le métier. |
| [SchedulerInterceptor](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/SchedulerInterceptor.java) | Entoure une exécution déjà verrouillée ; début, succès ou échec, sans masquer l'exception métier. |
| [SchedulerExecutionTrace](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/SchedulerExecutionTrace.java) | Fournit un identifiant unique aux logs INFO de début/fin ; restaure les traces imbriquées et nettoie le thread, même healthcheck désactivé. |
| [HealthcheckExceptionLogUtils](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckExceptionLogUtils.java) | Centralise DEBUG avec diagnostic expurgé et WARN sans stack pour les reprises ; conserve types et frames, sans les messages/champs sensibles HTTP ou SQL. |
| [HealthcheckClient](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckClient.java) | Contrat des échanges de supervision, remplaçable en test. |
| [RestHealthcheckClient](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/RestHealthcheckClient.java) | Implémentation HTTP, délais bornés, clé uniquement sur l'API de gestion, erreurs sans secrets. |
| [RemoteHealthcheck](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/RemoteHealthcheck.java) et [PingPhase](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/PingPhase.java) | Données distantes et phases début/succès/échec. |
| [HealthcheckService](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckService.java) | Contrat du registre nom/UUID, du catalogue et de l'URL publique locale. |
| [JdbcHealthcheckService](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/JdbcHealthcheckService.java) | Registre partagé durable ; catalogue lu dans la configuration, aucun repository métier. |
| [HealthcheckManager](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckManager.java) | Rapproche le catalogue distant, enregistre les UUID et le lien de relance, reprend après panne sous un verrou commun. |
| [HealthcheckController](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckController.java) | Vérifie principal et rôle Servlet, résout l'UUID, publie un événement local. |
| [HealthcheckEvent](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckEvent.java) | Transport du nom de job vers le listener fourni par le projet cible. |
| [HealthcheckProperties](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckProperties.java) | Paramètres locaux sous devops.healthcheck, avec validation à l'activation. |
| [HealthcheckConfiguration](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckConfiguration.java) | Assemblage explicite des composants, supervision conditionnelle. |
| [SchedulerInfrastructureConfiguration](../assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/SchedulerInfrastructureConfiguration.java) | Scheduling et ShedLock JDBC ; verrou avant supervision dans la chaîne AOP. |

Le [schéma SQL](../assets/healthcheck-support/src/main/resources/db/healthcheck-schema.sql)
et [l'exemple de configuration](../assets/healthcheck-support/examples/application-example.yml)
complètent les sources. Les [tests](../assets/healthcheck-support/src/test/java/dev/devopsteam/healthcheck/RestHealthcheckClientTest.java)
vérifient les flux sans supervision réelle. Le [guide d'intégration](first-scheduler.md)
décrit les étapes pour installer le tout dans le projet cible.

## Flux d'exécution

~~~text
Planification ou événement de relance
  → bean scheduler Spring injecté
    → acquisition du verrou partagé par ShedLock
      → supervision début
        → log INFO de début avec identifiant d'exécution
          → contrôle d'absence de transaction dans le scheduler
          → service métier synchrone, avec sa propre transaction si nécessaire
        → log INFO de fin dans finally avec le même identifiant
      → supervision succès ou échec
    → libération du verrou
~~~

Le verrou précède l'aspect dans la configuration ; un appel refusé par ShedLock
n'annonce donc pas une exécution réelle. L'aspect vérifie aussi que le verrou
est détenu. Les tests emploient deux contextes Spring sur la même base H2 pour
vérifier concurrence et passage de la relance par le proxy.

Le log initial est la première instruction de la méthode ; le log final est sa
dernière instruction exécutée, dans un finally. Le traitement peut échouer entre
les deux sans perdre la trace de fin ni masquer son exception. Cette corrélation
reste opérationnelle quand l'aspect healthcheck est désactivé.

## Catalogue et enregistrement

Le catalogue est explicite dans **devops.healthcheck.names**. L'identifiant doit
être stable, identique à la constante du scheduler et unique dans le périmètre
partagé. Le manager lit le catalogue distant, réutilise ou crée les checks, puis
conserve le mapping et leur URL publique de relance.

Un verrou programmatique distinct coordonne cet enregistrement entre instances.
Il ne suffit plus si sa durée maximale expire avant la fin de tous les échanges :
dimensionner ce TTL selon la taille du catalogue et les délais HTTP. Une panne
est signalée sans révéler ses paramètres ; le passage périodique réessaie.
Les logs corrélés de ce scheduler technique tracent son cycle de réconciliation,
y compris lorsqu'il n'a rien à faire ou qu'un autre nœud détient son verrou
programmatique. Les jobs métier portent leurs logs dans la méthode protégée
par l'interception ShedLock et ne les émettent pas lorsque celle-ci refuse l'appel.

Le registre accepte plusieurs écritures du même couple, mais refuse une
réaffectation silencieuse d'un nom à un autre UUID. Si un check a été supprimé
ou renommé sur le serveur distant, réconcilier explicitement le mapping et le
catalogue ; ne pas supprimer les identifiants en masse pour contourner un conflit.
Les écritures de registre ne doivent pas être englobées dans une transaction
métier qui inclurait les échanges réseau.

## Relance

Le lien publié est construit avec la racine publique du projet et la constante
de chemin du contrôleur : **/healthchecks/{uuid}/launch**. Aucun préfixe
applicatif hérité n'est requis. Le contrôleur refuse les requêtes anonymes,
celles sans rôle autorisé et les UUID non inscrits dans le catalogue actif.

Le listener appartient au projet cible : c'est lui qui sait quel traitement
appeler pour le nom reçu. Il appelle précisément la méthode annotée Scheduled du
bean injecté, qui porte également SchedulerLock et HealthcheckScheduler. Le même
verrou protège donc le cron et la relance ; s'il est occupé, le métier ne démarre
pas. Ni ce listener ni son appelant ne doivent transmettre une transaction au
scheduler. La publication d'événement n'est pas une preuve de réussite
d'un traitement asynchrone. Le lien GET conserve le comportement de relance du
mécanisme extrait ; adapter l'accès à la sécurité et aux conventions HTTP du
projet si nécessaire, en gardant lien et contrôleur cohérents.

## Points d'adaptation réels

- **Métier** : constantes, valeurs du catalogue, service appelé, listener, cadence,
  fuseau, durées des verrous et capacité à reprendre les effets déjà appliqués.
  Le scheduler reste hors transaction ; les unités de travail transactionnelles
  appartiennent à un service intermédiaire injecté, selon le
  modèle [Java](../assets/TransactionalService.java.template) ou
  [Kotlin](../assets/TransactionalService.kt.template).
- **Infrastructure** : packages, versions Java/Spring, DataSource et outil de
  migration, rôle d'exploitation et racine publique.
- **Supervision** : racine distante, clé et compatibilité avec l'API checks/ping.
  Le code n'aligne pas automatiquement le cron et le délai d'alerte du serveur.
- **Compatibilité** : le banc de compilation valide Java 17 / Spring Boot 3 /
  ShedLock 5 ; les API de Servlet et de Spring doivent être adaptées pour une
  autre base. Aucune application métier ou interface d'exploitation n'est livrée.

Les attributions des sources adaptées sont conservées dans les en-têtes et le
[fichier d'origine](../assets/healthcheck-support/NOTICE.md).
