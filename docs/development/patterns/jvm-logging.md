# Tracer les décisions en DEBUG en Java et Kotlin

Quand le DEBUG est activé, **les traces doivent permettre de reconstituer le
chemin suivi et les valeurs qui ont motivé chaque décision importante**, y
compris lorsque le traitement réussit. Appliquer cette règle pendant le
développement et la revue de tout code JVM créé ou modifié.

## Où ajouter une trace

Repérer les branches `if/else`, `switch`, `when`, les retours anticipés et
les alternatives. Dans la classe qui décide, nommer l'opération, indiquer
le choix réellement effectué et les valeurs utiles. Placer la trace dans la
branche, avant le retour ou l'appel, ou utiliser un résultat explicite qui
distingue les issues. Une seule trace peut rendre compte de plusieurs cas.

| Décision | Information utile en DEBUG |
| --- | --- |
| Validation, poursuite ou refus | Valeur contrôlée et borne applicable, ou présence du champ si son contenu est confidentiel. |
| Choix d'un traitement ou d'une requête | État métier, critères actifs et variante retenue, sans texte de recherche libre. |
| Lecture et pagination | Présence du résultat, décalage, limite, taille du lot et total déjà disponible. |
| Transition ou opération ignorée | État initial, état demandé et raison du choix. Ne pas annoncer un commit avant sa confirmation. |
| Cache, reprise ou appel distant | Cache utilisé ou expiré, tentative et seuil, choix du repli. |
| Événement ou tâche de fond | Type attendu, routage ou abandon, opération et résultat métier. Réutiliser l'identifiant de corrélation disponible. |

### Exemple de décision métier

Les deux variantes ci-dessous illustrent un lot différé quand il dépasse la
capacité disponible. La trace explique aussi le cas nominal. La classe porte
[`@Slf4j`](../kotlin-spring.md#loggers-java-et-kotlin) dans les deux langages.

```java
// Une capacité insuffisante diffère tout le lot pour éviter un envoi partiel.
if (size > capacity) {
    log.debug("Envoi différé [taille={}, capacité={}]", size, capacity);
    deferBatch();
    return;
}
log.debug("Envoi immédiat [taille={}, capacité={}]", size, capacity);
sendBatch();
```

```kotlin
// Une capacité insuffisante diffère tout le lot pour éviter un envoi partiel.
if (size > capacity) {
    log.debug("Envoi différé [taille={}, capacité={}]", size, capacity)
    deferBatch()
    return
}
log.debug("Envoi immédiat [taille={}, capacité={}]", size, capacity)
sendBatch()
```

## Garder des traces utiles et maîtrisées

- Employer `log.debug` avec les paramètres SLF4J `{}`. Donner un nom à chaque
  valeur pour comprendre les traces sans relire le code. Réutiliser les valeurs
  déjà calculées. Pour un calcul de diagnostic coûteux, vérifier
  `log.isDebugEnabled()` en Java ou `log.isDebugEnabled` en Kotlin. Une trace
  ne déclenche ni requête supplémentaire, ni chargement différé, ni effet de bord.
- Ne jamais exposer de secret, jeton, mot de passe, clé, donnée personnelle,
  contenu de requête ou objet métier complet. Préférer une présence, un
  état autorisé, un booléen ou un nombre. Ne pas appeler `toString()` sur
  une entité ou un DTO pour le diagnostic.
- Pour une boucle volumineuse, résumer par lot les éléments traités, ignorés
  et refusés avec leurs motifs. Éviter de tracer chaque itération, de répéter
  la même décision dans plusieurs couches ou de journaliser chaque accesseur.
- Conserver les INFO de début et de fin des [schedulers](java-scheduler.md).
  Une trace avant l'appel du proxy indique une tentative de relance. Seul le
  début de la méthode confirme l'entrée dans le traitement.
- Les traces de décision restent distinctes de la [gestion des exceptions](jvm-exceptions.md).
  Ne pas ajouter de `catch` pour les produire. Ne pas répéter une pile déjà
  journalisée en ERROR. Conserver les niveaux de logs configurés par le projet.

## Vérifier les chemins

Exercer un cas nominal et une alternative avec DEBUG activé sur la classe
concernée. À partir des seules traces, retrouver la branche, les valeurs
déterminantes et le résultat observé. Vérifier que les données sensibles
restent absentes. Avec DEBUG désactivé, résultats, appels et exceptions restent
identiques.

Les modèles [FooServiceImpl Java](../../../.agents/skills/jvm-services/assets/FooServiceImpl.java.template)
et [Kotlin](../../../.agents/skills/jvm-services/assets/FooServiceImpl.kt.template)
illustrent les contrôles et la pagination. Les listeners [Java](../../../.agents/skills/java-scheduler/assets/HealthcheckListener.java.template)
et [Kotlin](../../../.agents/skills/java-scheduler/assets/HealthcheckListener.kt.template)
illustrent le routage d'une relance. Les services asynchrones
[Java](../../../.agents/skills/java-async/assets/AsyncService.java.template)
et [Kotlin](../../../.agents/skills/java-async/assets/AsyncService.kt.template)
tracent le résultat métier avant son retour dans le Future.
