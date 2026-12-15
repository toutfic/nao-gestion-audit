# Pattern : tâche asynchrone Java/Kotlin avec Spring

## Forme du point d'entrée

Ce pattern s'applique aux modules Java et Kotlin avec les mêmes règles. Choisir
le modèle selon le langage du module et consulter les
[règles Kotlin/Spring](../kotlin-spring.md) pour les adaptations de langage.

Une tâche asynchrone du projet est portée par un bean Spring. En Java, elle
prend la forme publique suivante, avec un nom commençant par **on** :

```java
/**
 * Exécute le travail sur l'exécuteur Spring et expose son résultat à l'appelant.
 * Le service métier définit le sens de true/false ; les exceptions restent visibles.
 */
@Async
public Future<Boolean> onXXX(Demande demande) {
    boolean result = backgroundExecutionService.execute(
            "request.process", () -> serviceMetier.traiter(demande));
    return CompletableFuture.completedFuture(result);
}
```

Demande et serviceMetier sont à adapter au métier du projet. Le
[modèle complet](../../../.agents/skills/java-async/assets/AsyncService.java.template)
fournit les imports de java.util.concurrent.Future, CompletableFuture et
org.springframework.scheduling.annotation.Async, l'injection et la classe Spring.
La signature publique reste **Future<Boolean>** ; le Future temporaire retourné
dans le corps transmet le résultat à celui fourni par le proxy à l'appelant.

En Kotlin, conserver le même contrat sur une fonction membre d'une classe open :

```kotlin
/** Expose le résultat métier via le Future remis par le proxy Spring. */
@Async
open fun onXXX(demande: Demande): Future<Boolean> {
    val result = backgroundExecutionService.execute(
        "request.process", Callable { serviceMetier.traiter(demande) },
    )
    return CompletableFuture.completedFuture(result)
}
```

Le [modèle Kotlin complet](../../../.agents/skills/java-async/assets/AsyncService.kt.template)
fournit la classe, l'injection et les imports. Future<Boolean> reste le retour
public ; cette adaptation ne transforme pas le point d'entrée en coroutine.

BackgroundExecutionService est le contrat public du
[pattern des exceptions](jvm-exceptions.md), injecté avec le service métier.
Il exécute le Callable sur le thread worker courant et journalise l'échec une
fois en ERROR avec son propre logger avant de le propager dans le Future.
Le nom d'opération et `exceptionOrigin` distinguent les traitements observés
par le même composant. Kotlin importe aussi
java.util.concurrent.Callable. Remplacer request.process par un nom d'opération
explicite ; aucune tâche ni thread supplémentaire n'est créé par ce traitement.

La méthode et la classe sont proxifiables : méthode publique non statique et
non finale, classe non finale. L'appel traverse le bean injecté depuis un autre
composant. Le résultat true/false décrit une issue métier définie pour cette
tâche ; il ne sert pas à masquer les erreurs techniques. L'appelant peut observer
ces dernières via le Future, notamment sous forme d'ExecutionException lors de
get(). Une attente immédiate par get() fait attendre cet appelant ; son usage
dépend du besoin métier.

## Exécuteur de cette compétence

Définir ou réutiliser un **ThreadPoolTaskExecutor** et activer EnableAsync. Le
modèle de configuration [Java](../../../.agents/skills/java-async/assets/AsyncConfiguration.java.template)
ou [Kotlin](../../../.agents/skills/java-async/assets/AsyncConfiguration.kt.template)
fournit un bean nommé **taskExecutor**, sélectionnable par les annotations Async
sans qualificatif. Vérifier le choix réel si le projet possède plusieurs
exécuteurs ou un AsyncConfigurer existant. Fusionner la configuration au lieu
de créer des beans de même nom en concurrence.

Le bean est géré par Spring, y compris son initialisation et sa fermeture.
**Le développeur se charge du réglage de ThreadPoolTaskExecutor** selon son
application : nombre de threads de base, plafond et capacité de file. Les
valeurs livrées servent d'exemple et ne constituent pas un dimensionnement
universel. La configuration valide leur cohérence ; la saturation est signalée
explicitement plutôt que perdre silencieusement une soumission.

L'[exemple de paramètres](../../../.agents/skills/java-async/assets/examples/application-example.yml)
utilise les correspondances suivantes, à intégrer à la configuration de la cible :

| Variable d'environnement proposée | Propriété du projet |
| --- | --- |
| ASYNC_CORE_POOL_SIZE | devops.async.core-pool-size |
| ASYNC_MAX_POOL_SIZE | devops.async.max-pool-size |
| ASYNC_QUEUE_CAPACITY | devops.async.queue-capacity |

Le dossier du skill ne charge pas automatiquement cet exemple. Les réglages
sont fournis par le projet et son déploiement ; aucune valeur personnelle
d'environnement n'est à lire ou à afficher pour préparer l'intégration.

## Intégration et vérifications

Suivre le [skill java-async](../../../.agents/skills/java-async/SKILL.md) : examiner
l'existant, adapter les modèles du langage cible dans les packages du projet et intégrer
leur configuration. Les dépendances sont celles de Spring du projet cible.
Le point d'entrée Async reste distinct d'un point d'entrée Scheduled.

Appliquer le [pattern des packages](jvm-packages.md) dans les deux langages :
configuration partagée dans com.calinfo.nomapplication.config, méthode asynchrone
dans son domaine et dépendances réduites. Le modèle concret public convient s'il
ne consomme pas de détail impl caché. Si le traitement appartient à impl, exposer
une interface publique portant le contrat Future et injecter cette interface ;
conserver l'annotation Async sur la méthode concrète proxifiée.

Les vérifications utiles portent sur le retour du Future avant la fin du métier,
le choix du thread d'exécution, le résultat true/false, les exceptions et la
saturation lorsque la configuration de l'exécuteur change. Un simple contrôle
de la présence de l'annotation ne prouve pas que l'appel traverse le proxy.

Références techniques : [contrat Async](https://docs.spring.io/spring-framework/docs/6.1.14/javadoc-api/org/springframework/scheduling/annotation/Async.html)
et [activation et sélection de l'exécuteur](https://docs.spring.io/spring-framework/docs/6.1.14/javadoc-api/org/springframework/scheduling/annotation/EnableAsync.html).
