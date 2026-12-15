---
name: java-scheduler
description: >-
  Créer, modifier ou examiner un scheduler Java ou Kotlin avec Spring : tâche planifiée, cron,
  traitement périodique ou nocturne, relance automatique. Appliquer Scheduled,
  SchedulerLock et HealthcheckScheduler en intégrant le code healthcheck embarqué
  si le projet n'en dispose pas. Ne concerne pas les automatisations personnelles
  ni les schedulers d'un autre environnement.
---

# Schedulers Java/Kotlin avec Spring

## Références

Lire le [pattern du projet](../../../docs/development/patterns/java-scheduler.md)
avant de coder. Ce skill **embarque le code nécessaire** dans le
[kit healthcheck](assets/healthcheck-support/pom.xml). Il n'exige l'accès à aucun
autre dépôt ni artefact applicatif privé. Résoudre les liens depuis ce fichier.
Choisir les modèles selon le langage du module. Pour Kotlin, lire aussi les
[règles de langage et d'interopérabilité](../../../docs/development/kotlin-spring.md).
Avant de créer ou renommer les types, appliquer aussi le
[pattern des stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md).
Appliquer aussi le [pattern des packages](../../../docs/development/patterns/jvm-packages.md) :
placement du scheduler décidé au cas par cas, configurations partagées dans
config, contrats healthcheck consommés par les domaines hors impl. Le scheduler
peut être visible s'il aide à comprendre le fonctionnement du package ; un
détail interne va dans impl. Seul le scheduler caché impose à son listener direct
de rester dans le même périmètre interne.
En Java et Kotlin, placer `@Slf4j` sur la classe du scheduler. Utiliser
`log.info` au début et à la fin sans déclarer de logger manuel. Vérifier
la [génération Lombok](../../../docs/development/kotlin-spring.md#loggers-java-et-kotlin).
En [DEBUG](../../../docs/development/patterns/jvm-logging.md), préciser pourquoi
une relance est ignorée ou transmise au proxy. Dans le traitement, tracer les
choix et compteurs utiles sans déplacer les deux INFO de début et de fin.
Pour les erreurs, lire le [pattern des exceptions](../../../docs/development/patterns/jvm-exceptions.md) :
aucune capture métier uniquement pour logger, ErrorHandler central sur le pool,
et DEBUG avec diagnostic expurgé + WARN sans stack pour les reprises techniques.

## 1. Examiner le projet cible

Identifier d'abord le langage du module (Java, Kotlin ou mixte), puis le service métier, la cadence, le fuseau et la durée maximale du
traitement. Chercher les usages de Scheduled, SchedulerLock, HealthcheckScheduler,
HealthcheckService, HealthcheckEvent, EnableScheduling, EnableSchedulerLock et
LockProvider, puis examiner migrations et règles d'accès.
Vérifier la configuration de ThreadPoolTaskScheduler : sa capacité doit être
raisonnablement bornée, avec réglage par le développeur selon l'application.
Réutiliser le bean existant.
Vérifier également son ErrorHandler : raccorder le modèle
[SchedulerErrorHandler](../jvm-exceptions/SKILL.md#modèles) via l'interface Spring,
sans dépendance depuis config vers une classe impl. La relance HTTP synchrone
conserve sa propre gestion centralisée. Aucune exception ne doit être silencieuse.

Distinguer une infrastructure absente, partielle ou opérationnelle. Une annotation
ou une dépendance seule ne prouve pas que supervision, verrou et relance sont
câblés. Examiner la raison d'une supervision désactivée avant de l'activer.

## 2. Installer les sources embarquées si nécessaire

Lire [le guide d'intégration](references/first-scheduler.md), puis intégrer ou
compléter les sources du [kit](assets/healthcheck-support/src/main/java/dev/devopsteam/healthcheck/HealthcheckConfiguration.java)
dans le projet cible : adapter les packages, fusionner les dépendances standard,
ajouter les migrations, raccorder la configuration par les scans appropriés et
brancher les paramètres. Respecter la carte de placement du guide : la configuration
extérieure ne nomme pas les détails cachés d'un autre impl.
Si l'outil est Liquibase, lire son [pattern](../../../docs/development/patterns/liquibase-migrations.md)
et porter le contrat SQL en change types XML avec versions et rollback par changeset.
Dans un module Kotlin, écrire les nouveaux composants en Kotlin. Réutiliser une
infrastructure JVM compatible déjà intégrée ; si une installation native Kotlin
est nécessaire, adapter les sources complètes embarquées selon le guide de
langage, sans demander un autre dépôt ni imposer un nouveau module Java.
Raccorder les variables d'environnement du projet cible décrites dans ce guide :
HEALTHCHECK_ENABLED, HEALTHCHECK_BASE_URL, HEALTHCHECK_API_KEY et
APPLICATION_PUBLIC_BASE_URL. Leur injection appartient à la configuration et au
déploiement de ce projet ; ne pas inscrire leurs valeurs dans le code de support.

**Ne pas demander à l'utilisateur de fournir une bibliothèque externe ni consulter
un projet historique pour retrouver le code : les classes, le SQL, la
configuration d'exemple et les tests sont livrés ici.** Ne pas remplacer le kit
par la consigne vague d'implémenter un équivalent. Son POM sert de banc de
compilation ; il n'impose ni publication de JAR ni nouveau module au projet cible.

Réutiliser une infrastructure locale déjà complète sans dupliquer annotation,
aspect, contrôleur, provider ou registre. Dans une installation partielle,
reprendre seulement les composants manquants et vérifier les contrats existants.

Le [plan du code embarqué](references/implementation.md) précise ses composants,
ses flux et ses points d'adaptation.

## 3. Raccorder le traitement

- Définir une constante stable dans HealthcheckValue, identique pour le nom de
  healthcheck, le verrou et le routage de relance. Adapter
  le modèle des identifiants [Java](assets/HealthcheckValue.java.template) ou
  [Kotlin](assets/HealthcheckValue.kt.template).
- Ajouter sa valeur au catalogue local : avec l'implémentation fournie,
  la liste de configuration devops.healthcheck.names alimente getAllInitialName().
- Adapter le scheduler [Java](assets/Scheduler.java.template) ou
  [Kotlin](assets/Scheduler.kt.template), puis le listener
  [Java](assets/HealthcheckListener.java.template) ou
  [Kotlin](assets/HealthcheckListener.kt.template), aux packages du projet.
  Choisir __SCHEDULER_PACKAGE__ selon le rôle réel : nettoyage interne des données
  du domaine dans impl, ou interaction périodique visible avec un service externe
  si elle aide à comprendre le package, par exemple. Ces cas sont illustratifs.
  Si le scheduler est caché, __LISTENER_PACKAGE__ reste dans le même périmètre impl.
  S'il est visible, le listener peut être dans un autre package autorisé. Les
  contrats et constantes consommés respectent les frontières sous com.calinfo.nomapplication.
  Le scheduler est un bean proxifiable sans argument : public void en Java,
  fonction publique retournant Unit en Kotlin. Les modèles Kotlin déclarent
  explicitement open les classes et fonctions interceptées.
- Appliquer les trois annotations au même point d'entrée. Justifier cadence,
  fuseau du cron et durée du verrou. Ne pas reprendre une durée d'exemple
  indépendamment du temps de traitement.
- Faire appeler ce point d'entrée via le bean scheduler injecté par le listener.
  C'est exactement la méthode annotée Scheduled, SchedulerLock et
  HealthcheckScheduler, afin de traverser le même verrou que le cron. Si ce
  verrou est détenu, la tentative n'exécute pas le traitement. Un appel direct
  au service, un auto-appel par this ou une instance créée avec new contournerait
  ce chemin.
- Garder le log INFO de début comme première instruction et le log INFO de fin
  comme dernière instruction dans finally, avec le même identifiant par exécution.
  Le modèle utilise le helper embarqué SchedulerExecutionTrace, indépendant de
  l'activation du healthcheck. Ne pas absorber l'exception métier.
- Garder le scheduler hors transaction : aucune annotation transactionnelle sur
  la méthode, la classe ou son héritage ; vérifier aussi le listener et les
  autres appelants. Le garde du modèle refuse une transaction entrante.
  Si nécessaire, déléguer à un bean de service intermédiaire injecté, selon
  le modèle transactionnel [Java](assets/TransactionalService.java.template) ou
  [Kotlin](assets/TransactionalService.kt.template).
- Réutiliser l'endpoint et les tables installés. Un job supplémentaire n'ajoute
  ni contrôleur ni table de verrou.
- Maintenir le traitement synchrone à l'intérieur du verrou et conserver l'appel
  synchrone du listener fourni vers le scheduler.

## 4. Vérifier

Exécuter les tests utiles du projet et ceux du kit adaptés à l'intégration.
Vérifier catalogue, routage vers le bean proxifié, exclusion multi-instance,
pings début/fin/échec, logs INFO corrélés sur succès et erreur, absence de
transaction dans le scheduler et accès à la relance. Pour l'installation, vérifier aussi
persistance des UUID, enregistrement distant et reprise après panne.

Le kit se vérifie avec Maven depuis son dossier, sans projet externe ni serveur
de supervision réel. Adapter sa base Java 17 / Spring Boot 3 au dépôt cible,
sans mettre à niveau toute l'application par effet de bord.
Pour Kotlin, compiler les modèles matérialisés dans le build du projet et
vérifier les proxys et l'interopérabilité ; le POM du kit reste celui de son
implémentation de référence Java/JVM.

Ne pas déclarer l'intégration terminée si des classes, le verrou partagé,
la migration ou le raccordement de relance manquent. Décrire les adaptations
réalisées et les vérifications, et documenter en français le code modifié.
