# Pattern : scheduler Java/Kotlin avec Spring

## Intention et périmètre

Tout nouveau traitement périodique de ce projet, écrit en Java ou Kotlin avec Spring, associe :

1. `@Scheduled` pour déclencher le traitement dans chaque instance ;
2. `@SchedulerLock` pour coordonner ces instances au moyen d'un stockage partagé ;
3. `@HealthcheckScheduler` pour superviser l'exécution et permettre sa relance.

Le code nécessaire est livré dans le [kit autonome du skill](../../../.agents/skills/java-scheduler/assets/healthcheck-support/pom.xml).
Cette convention s'applique aussi quand la demande parle de traitement nocturne, de synchronisation
récurrente ou de relance automatique. Une modification d'un autre mécanisme
existant demande d'abord d'en comprendre le contrat ; ce template n'autorise pas
une migration générale de l'application.

Choisir les modèles du langage du module cible. Les
[règles Kotlin/Spring](../kotlin-spring.md) précisent la syntaxe, les proxys et
le raccordement au code JVM fourni ; les invariants ci-dessous restent communs.

En Java et Kotlin, placer `@Slf4j` sur la classe du scheduler et employer
`log` sans champ manuel. Vérifier la [génération du logger](../kotlin-spring.md#loggers-java-et-kotlin).
Les trois annotations de planification et de supervision restent sur la méthode.

## Forme attendue en Java

```java
/**
 * Déclenche le traitement métier sous le même verrou pour le cron et la relance.
 * La durée du verrou est un paramètre d'exploitation à justifier pour ce job.
 */
@HealthcheckScheduler(HealthcheckValue.NOM)
@SchedulerLock(name = HealthcheckValue.NOM, lockAtMostFor = "${jobs.nom.lock-at-most-for}")
@Scheduled(cron = "${jobs.nom.cron}", zone = "${jobs.nom.zone}")
public void setXXX() {
    log.info("Début du scheduler {} [executionId={}]", HealthcheckValue.NOM, SchedulerExecutionTrace.begin());
    try {
        // Refuse une transaction héritée de l'appelant avant tout travail métier.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Le scheduler doit être exécuté hors transaction");
        }
        LockAssert.assertLocked();
        serviceMetier.traiter();
    } finally {
        log.info("Fin du scheduler {} [executionId={}]", HealthcheckValue.NOM, SchedulerExecutionTrace.end());
    }
}
```

Cet extrait est un exemple d'intégration : `NOM`, le service et les propriétés
doivent être définis dans le projet cible. Vérifier que sa version de ShedLock
résout les paramètres d'annotation ; sinon utiliser une durée ISO-8601 explicite,
documentée et adaptée au job. `fixedDelayString` ou `fixedRateString` peuvent
remplacer le cron si le besoin le demande. Le fuseau concerne les expressions
cron ; les heures persistées et comparées doivent respecter la convention de
dates du projet.

La classe est un bean Spring. Le point d'entrée est public, sans argument,
non statique et non final, dans une classe proxifiable. Le
[modèle complet](../../../.agents/skills/java-scheduler/assets/Scheduler.java.template)
fournit les imports, l'annotation de classe et la délégation au service.

## Forme attendue en Kotlin

Dans un bean Kotlin proxifiable, la même méthode est une fonction publique
sans argument et retournant Unit :

```kotlin
/** Déclenche le même traitement sous verrou depuis le cron et la relance. */
@HealthcheckScheduler(HealthcheckValue.NOM)
@SchedulerLock(name = HealthcheckValue.NOM, lockAtMostFor = "\${jobs.nom.lock-at-most-for}")
@Scheduled(cron = "\${jobs.nom.cron}", zone = "\${jobs.nom.zone}")
open fun setXXX(): Unit {
    log.info("Début du scheduler {} [executionId={}]", HealthcheckValue.NOM, SchedulerExecutionTrace.begin())
    try {
        // Refuse une transaction héritée de l'appelant avant tout travail métier.
        check(!TransactionSynchronizationManager.isActualTransactionActive()) {
            "Le scheduler doit être exécuté hors transaction"
        }
        LockAssert.assertLocked()
        serviceMetier.traiter()
    } finally {
        log.info("Fin du scheduler {} [executionId={}]", HealthcheckValue.NOM, SchedulerExecutionTrace.end())
    }
}
```

Le [modèle Kotlin complet](../../../.agents/skills/java-scheduler/assets/Scheduler.kt.template)
fournit la classe open annotée, l'injection par constructeur et les imports.
Les expressions Spring gardent leur dollar échappé. Employer
l'[object de constantes](../../../.agents/skills/java-scheduler/assets/HealthcheckValue.kt.template),
le [listener Kotlin](../../../.agents/skills/java-scheduler/assets/HealthcheckListener.kt.template)
et, si nécessaire, le
[service transactionnel Kotlin](../../../.agents/skills/java-scheduler/assets/TransactionalService.kt.template).

## Relance par l'URL et l'événement

Le chemin est : URL du monitoring → contrôleur de l'application → HealthcheckEvent
→ listener → **méthode exacte portant les trois annotations du scheduler**.
Le listener appelle cette méthode sur le bean Spring injecté ; appeler le service
métier ou une autre méthode ne reproduit pas le point d'entrée attendu.

Le même verrou ShedLock couvre ainsi le cron et la relance. Si ce verrou est
encore détenu par une exécution, la tentative est ignorée ; elle n'attend pas une
place et ne relance pas le métier. Cette protection dépend du stockage partagé,
du même nom de verrou et de sa durée de validité, décrits ci-dessous.

## Logs de début et de fin corrélés

La première instruction de la méthode est un log **INFO** de début. La dernière
instruction exécutée à sa sortie est un log **INFO** de fin, dans un **finally**.
Les deux incluent le nom du scheduler et le même identifiant unique d'exécution.
Deux appels successifs ou concurrents de jobs distincts utilisent des identifiants
différents. Le log final dit « Fin », sans déclarer un succès en cas d'exception.

Le helper embarqué **SchedulerExecutionTrace** crée l'identifiant dans l'argument
du premier log et le restitue dans celui du dernier. Il fonctionne aussi quand
le healthcheck est désactivé, restaure un contexte imbriqué et nettoie le thread
à la sortie. Le scheduler garde un traitement synchrone pour conserver ce cycle.
Pour les jobs portant le triplet d'annotations, une tentative refusée par
ShedLock n'entre pas dans la méthode et ne produit donc pas de faux logs de
début/fin de traitement. Le manager technique d'enregistrement est un bootstrap
à verrou programmatique : ses logs tracent ses cycles de réconciliation, comme
précisé dans le plan du code embarqué.

## Frontière transactionnelle

**Un scheduler ne s'exécute jamais dans une transaction.** Ne placer aucune
annotation transactionnelle sur sa méthode/fonction, sa classe ou une classe parente.
Le listener et les autres appelants du scheduler restent eux aussi hors
transaction pour ne pas lui transmettre une transaction déjà ouverte. Le garde
fourni dans le modèle refuse cette situation avant le traitement métier.

Si le métier nécessite une transaction, le scheduler appelle un **bean de service
intermédiaire injecté**, dont la méthode porte la frontière transactionnelle.
L'appel traverse le proxy Spring ; un auto-appel dans la classe du scheduler ne
remplace pas ce service. Adapter le
modèle de service transactionnel [Java](../../../.agents/skills/java-scheduler/assets/TransactionalService.java.template)
ou [Kotlin](../../../.agents/skills/java-scheduler/assets/TransactionalService.kt.template)
à l'unité de travail réelle. Les pings de supervision et l'orchestration restent
en dehors de sa transaction. Les exceptions métier continuent de se propager.

## Emplacement dans les domaines

Appliquer le [pattern des packages](jvm-packages.md), en Java comme en Kotlin.
Choisir l'emplacement du scheduler **au cas par cas**, selon son utilité pour
comprendre la fonctionnalité proposée par le package. Un nettoyage de données
du domaine peut rester dans impl ; un appel périodique à un service externe peut
rester visible hors impl si cette interaction explique le fonctionnement du
package. Ces exemples ne rendent aucun placement automatique.

Si le scheduler est caché, le listener qui référence sa classe appartient au même
périmètre impl. S'il est visible, le listener peut être dans un autre package
autorisé. Dans les deux cas, respecter les dépendances : aucun type extérieur
ne référence un détail caché dans impl, même si le scheduler est public.
Les interfaces, événements et annotations de supervision utiles à l'extérieur
restent des contrats accessibles. Les configurations partagées sont lisibles dans
config. La carte du guide d'intégration adapte le namespace du banc healthcheck
sous com.calinfo.nomapplication sans importer des détails impl depuis config.

## Configuration simple des pools

Prévoir un **ThreadPoolTaskScheduler** avec un nombre de threads borné pour les
schedulers. Réutiliser le bean déjà configuré. Le développeur choisit et ajuste
sa capacité selon les ressources et la charge de son application.

Raccorder aussi le ErrorHandler central du
[pattern des exceptions](jvm-exceptions.md) au ThreadPoolTaskScheduler via
setErrorHandler. Depuis config, injecter le contrat Spring ErrorHandler et le
qualificatif schedulerErrorHandler, sans importer son implémentation interne.
Le handler trace les échecs en ERROR avec exception et laisse les prochaines
échéances possibles ; le scheduler ne masque pas ses erreurs dans un catch local.
La relance synchrone depuis HTTP reste traitée par la frontière HTTP.

## Invariants

| Sujet | Règle et raison |
| --- | --- |
| Identité | Une constante stable de `HealthcheckValue` relie supervision, nom de verrou, catalogue et listener. Une renumérotation peut créer un nouveau check ou séparer des verrous pendant un déploiement. |
| Catalogue | Le job doit figurer dans la liste enregistrée au démarrage. Le registre fourni lit devops.healthcheck.names ; l'annotation seule ne découvre pas cette liste. |
| Relance | UUID → nom enregistré → événement → listener → méthode annotée `@Scheduled` du bean proxifié, avec le même `@SchedulerLock` et le même `@HealthcheckScheduler`. |
| Verrou | Les instances partagent le même provider, stockage et nom. Un verrou local en mémoire ne coordonne pas les instances derrière le load balancer. |
| Durée | `lockAtMostFor` dépasse la durée maximale estimée avec une marge justifiée. S'il expire avant la fin du job, un autre nœud peut entrer. |
| Déclenchements courts | ShedLock évite le chevauchement pendant la détention du verrou. Selon la cadence, `lockAtLeastFor` peut être utile pour éviter des départs rapprochés après libération. |
| Rejouabilité | Le verrou ne garantit pas une exécution exactement une fois. Le métier doit supporter les reprises et les effets déjà appliqués. |
| Exécution | Le point d'entrée attend la fin du travail réel. Un simple départ vers un autre thread peut libérer le verrou et annoncer un succès trop tôt. Le listener fourni appelle ce point d'entrée synchroniquement. |
| Supervision | Une exécution réelle émet début puis succès ou échec. Une exception métier reste visible et n'est pas convertie en succès. Une tentative ignorée faute de verrou n'est pas une exécution. |
| Logs | Un log INFO ouvre la méthode ; un log INFO dans `finally` clôt cette invocation avec le même identifiant unique, aussi en cas d'erreur et quand le healthcheck est désactivé. |
| Transactions | Le scheduler et son chemin d'appel sont hors transaction. Un bean intermédiaire injecté porte les transactions métier nécessaires. |
| Panne de supervision | Une panne réseau, de registre ou de ping ne doit pas masquer l'exception métier ni empêcher le métier. Le code embarqué isole ces erreurs, borne les délais réseau et réessaie l'enregistrement. Vérifier le comportement après adaptation au projet. |
| Accès | La relance modifie l'état métier : elle utilise l'authentification et l'autorisation d'administration ou d'exploitation du projet. Un UUID n'est pas une autorisation. |

L'ordre des trois annotations est une convention de lecture, pas une garantie
d'ordre des aspects. Lors d'une installation nouvelle, placer la supervision à
l'intérieur de l'acquisition effective du verrou et le confirmer par un test.
Pour une infrastructure existante, vérifier l'ordre réel avant de le modifier.

## Premier scheduler, infrastructure partielle et suivants

Consulter [le skill](../../../.agents/skills/java-scheduler/SKILL.md), puis :

- **Infrastructure absente** : suivre
  [la procédure d'installation](../../../.agents/skills/java-scheduler/references/first-scheduler.md).
  Intégrer les sources embarquées et leurs migrations, pas seulement l'annotation.
- **Infrastructure partielle** : compléter les composants manquants. La présence
  d'une annotation ou d'un scheduler historique ne prouve pas que le
  verrou, la relance et l'enregistrement sont opérationnels.
- **Infrastructure opérationnelle** : réutiliser les composants ; ajouter la
  constante, les trois annotations, l'entrée du catalogue et le routage listener.

## Vérifications utiles

Adapter les tests au périmètre modifié ; ne pas créer des tests qui se contentent
de compter les annotations ou de comparer le texte généré.

- **Ajout d'un job** : le catalogue contient son identifiant ; le listener
  sélectionne le bon job, ignore les autres et appelle sa méthode annotée
  `@Scheduled` sur le bean proxifié ; le
  traitement respecte ses règles métier et ses reprises.
- **Traces et transactions** : succès et erreur produisent chacun un début et
  une fin INFO avec le même identifiant d'exécution ; un nouvel appel reçoit un
  nouvel identifiant. Le scheduler est hors transaction, son service peut en
  ouvrir une, et un appelant déjà transactionnel est refusé avant le métier.
- **Installation ou changement du verrou** : deux contextes/nœuds et une base
  de test commune tentent le même job simultanément ; un seul entre dans le
  traitement pendant la détention du verrou. Vérifier aussi qu'une relance ne
  contourne pas ce verrou. Un test avec deux verrous locaux ne valide pas le
  comportement multi-instance.
- **Installation ou changement de la supervision** : serveur simulé ; création
  ou récupération du check, conservation de son UUID et URL de relance ; séquences
  début/succès et début/échec ; panne réseau bornée sans perte de l'erreur métier.
- **Installation ou changement de la relance** : authentification, autorisation,
  UUID inconnu, événement publié, routage et résultat HTTP honnête. Un accusé de
  réception asynchrone ne prétend pas que le traitement a réussi.
- **Combinaison des aspects** : un concurrent sans verrou ne lance pas le métier
  et n'émet pas de faux cycle début/succès ; les appels manuels utilisent bien le
  proxy. Ne pas déduire ces garanties du seul ordre des annotations.

Les migrations doivent expliquer en français pourquoi le stockage est partagé,
préserver les données et suivre l'outil et le dialecte du dépôt. Les tests doivent
documenter l'invariant qu'ils protègent. Ne pas contacter la supervision réelle
pendant la construction ou la validation du code.

## Code fourni et limites

Le [plan du code embarqué](../../../.agents/skills/java-scheduler/references/implementation.md)
décrit les composants livrés et leur raccordement. Les sources et leurs tests
sont présents dans le dépôt, sans dépendance à un module applicatif privé.

Pour la version réellement utilisée dans le projet cible, vérifier les détails
dans les documentations officielles : [ShedLock](https://github.com/lukas-krecan/ShedLock),
[proxies Spring](https://docs.spring.io/spring-framework/reference/core/aop/proxying.html)
et [planification Spring](https://docs.spring.io/spring-framework/reference/integration/scheduling.html).
Les versions du banc de compilation et les durées d'exemple ne sont pas des
exigences universelles pour le projet cible.
