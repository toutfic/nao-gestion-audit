---
name: java-async
description: >-
  Créer ou modifier une tâche asynchrone Java ou Kotlin avec Spring, un traitement en arrière-plan
  avec résultat Future ou une méthode Async. Appliquer la forme publique
  onXXX(...) retournant un Future de Boolean et définir son ThreadPoolTaskExecutor configurable.
  Ne concerne pas la seule planification d'un scheduler.
---

# Tâches asynchrones Java/Kotlin avec Spring

Lire le [pattern asynchrone](../../../docs/development/patterns/java-async.md)
avant de modifier le code. Les ressources de ce skill suffisent pour intégrer
la méthode et sa configuration, avec les sources du
[skill exceptions](../jvm-exceptions/SKILL.md) pour le traitement central des
échecs de fond, sans dépendance applicative privée.
Choisir les modèles selon le langage du module. Pour Kotlin, consulter aussi les
[règles Kotlin/Spring](../../../docs/development/kotlin-spring.md).
Avant de créer ou renommer les types, appliquer aussi le
[pattern des stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md).
Choisir les emplacements selon le [pattern des packages](../../../docs/development/patterns/jvm-packages.md) :
configuration dans config global, service concret public seulement s'il respecte
les frontières ; une implémentation cachée expose un contrat public injecté.

## Examiner l'existant

Identifier le langage et le build du module, puis repérer les méthodes Async, EnableAsync, les beans ThreadPoolTaskExecutor et
taskExecutor, ainsi que tout AsyncConfigurer qui choisirait déjà l'exécuteur.
Identifier le service métier et le sens du résultat booléen. Réutiliser les
composants compatibles ; ne pas déclarer une seconde configuration concurrente.

## Appliquer la forme demandée

- Adapter le modèle de tâche [Java](assets/AsyncService.java.template) ou
  [Kotlin](assets/AsyncService.kt.template). La méthode
  est publique, proxifiable, nommée onXXX et retourne exactement Future<Boolean>.
  Elle porte l'annotation Async au niveau de la méthode.
  En Kotlin, conserver fun onXXX(...): Future<Boolean>, avec une classe et une
  fonction open comme dans le modèle. Ce contrat reste non suspendu.
- L'appelant utilise le bean injecté ; un appel interne par this contournerait
  l'exécution asynchrone Spring. Conserver le point d'entrée sur un bean distinct.
- Retourner le résultat métier avec CompletableFuture.completedFuture(result)
  depuis le corps exécuté par le worker, tout en conservant Future<Boolean>
  dans la signature publique. Une exception technique doit rester observable
  à travers le Future ; ne pas la convertir systématiquement en false.
- Tracer en [DEBUG](../../../docs/development/patterns/jvm-logging.md) les
  choix utiles au diagnostic et le résultat métier avec le nom de l'opération.
  Distinguer un résultat négatif d'un échec sans exposer le contenu de la demande.
- Injecter BackgroundExecutionService selon le modèle et remplacer
  __EXCEPTION_PACKAGE__ par le domaine commun intégré et __TASK_OPERATION__ par
  le nom de l'opération. Son execute s'effectue sur le thread Async courant,
  journalise l'échec avec son logger, le nom de l'opération et l'origine de
  l'exception, puis le propage vers le Future. Un Future ignoré ne doit pas
  rendre la panne silencieuse. Ne pas
  ajouter un catch local autour de chaque méthode ni utiliser l'uncaught handler
  des méthodes void pour prétendre couvrir les retours Future.
- Définir ou adapter la configuration [Java](assets/AsyncConfiguration.java.template)
  ou [Kotlin](assets/AsyncConfiguration.kt.template) :
  activer EnableAsync et fournir un ThreadPoolTaskExecutor Spring. Le modèle le
  nomme taskExecutor pour les méthodes Async sans qualificatif. Si le projet
  emploie un AsyncConfigurer, vérifier qu'il route bien vers l'exécuteur retenu.
- Fusionner [les paramètres d'exemple](assets/examples/application-example.yml)
  dans la configuration du projet cible. Le développeur ajuste core, maximum et
  capacité de file ; les valeurs fournies sont illustratives. Garder des limites
  cohérentes et un comportement de saturation explicite.
- Conserver les points d'entrée Async distincts des méthodes Scheduled ; une
  tâche asynchrone n'est pas une modification du point d'entrée scheduler.

## Vérifier et restituer

Vérifier l'exécution réelle sur le bon exécuteur via le proxy, le Future rendu
avant la fin du travail, le résultat booléen et la propagation des exceptions.
Vérifier aussi le log ERROR avec Throwable avant même l'observation du Future,
et la conservation du résultat d'échec sans conversion générique en false.
Si l'exécuteur est installé ou modifié, vérifier ses limites et la saturation.
Dans le build Kotlin, vérifier aussi l'ouverture des proxys et la résolution des
expressions Spring, dont le dollar est échappé dans les chaînes Kotlin.
Ne pas lancer le métier réel en production pour ces vérifications.

Indiquer le bean choisi, les paramètres laissés au réglage du développeur,
la signification du booléen et les validations réalisées. Documenter en français
les responsabilités et les décisions près du code modifié.
