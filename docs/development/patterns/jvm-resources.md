# Pattern : propriété et fermeture des ressources Java/Kotlin

## Celui qui ouvre ferme

La méthode qui ouvre ou acquiert une ressource fermable en est responsable
jusqu'à sa fermeture, y compris si elle la transmet à plusieurs méthodes.
Les appels intermédiaires ne transfèrent pas implicitement cette responsabilité.
Une méthode recevant un flux déjà ouvert l'emprunte : elle ne le ferme pas,
sauf transfert de propriété explicite et documenté.

Cette règle concerne les ressources dont le contrat impose une fermeture,
notamment InputStream, OutputStream et les Stream adossés à une ressource I/O.
Respecter aussi la propriété d'une ressource gérée par Spring, un serveur HTTP
ou un autre conteneur ; ne pas fermer un flux qu'il possède encore.

Documenter la propriété dans les contrats : qui ouvre, qui utilise, qui ferme
et quand la ressource peut encore être utilisée. Éviter de retourner une
ressource déjà fermée ou de démarrer un travail asynchrone qui la conserverait
après la fin de sa portée propriétaire.

## Java : try-with-resources

Privilégier try-with-resources pour les Closeable/AutoCloseable : la fermeture
est garantie à la sortie de portée, sur succès ou sur exception. Une ressource
ouverte avant l'échec de l'ouverture suivante est elle aussi libérée.
Un finally manuel reste possible si le contrat l'impose ; ne pas ajouter un
catch uniquement pour fermer ou journaliser.

Si le traitement puis la fermeture échouent, conserver l'exception du traitement
et les erreurs de fermeture supprimées (suppressed), plutôt que masquer le
premier échec. La [gestion centralisée des exceptions](jvm-exceptions.md) reçoit
ces diagnostics. Respecter l'ordre inverse de fermeture des ressources ouvertes.

## Kotlin : use

Employer use sur une ressource possédée, dans la variante adaptée au contrat
Closeable/AutoCloseable et à la version du projet. Une chaîne de use imbriqués
permet de gérer plusieurs acquisitions et leurs sorties exceptionnelles.
**run seul n'assure aucune fermeture.** Ne pas utiliser use sur un flux emprunté,
puisque sa sortie fermerait une ressource appartenant à l'appelant.

Les mécanismes du langage restent préférables à une infrastructure générique
de fermeture inventée pour le projet. Les erreurs remontent selon le pattern
exceptions, sans devenir un résultat de succès ou un log local répété.

## Wrappers et transfert de propriété

Un wrapper de flux peut fermer le flux sous-jacent lorsqu'il est fermé.
Examiner ce comportement avant de l'envelopper : emprunter un flux n'autorise
pas à le fermer indirectement via son wrapper. À l'inverse, ne pas perdre une
ressource possédée en oubliant son wrapper responsable de la fermeture.

Un contrat peut explicitement céder la propriété d'une ressource ouverte ou
retournée. Dans ce cas, indiquer le nouveau propriétaire et ses obligations.
Ce transfert reste une décision explicite, pas une déduction du nombre d'appels.

## Modèles intégrables

Le [skill ressources](../../../.agents/skills/jvm-resources/SKILL.md) fournit
StreamOpener et StreamWriterHelper dans les deux langages. L'ouverture différée
par StreamOpener crée un flux dont le helper reçoit la propriété ; son write
le ferme après délégation à writeTo. writeTo emprunte un flux et ne le ferme pas.
Le modèle illustre ces deux contrats sans imposer une factory de flux à tous
les usages du projet : un try-with-resources/use direct convient aussi.

Les IOException du contrat I/O sont propagées avec leurs causes et suppressed.
Ce helper n'ouvre pas de transaction de données. Une traduction vers une base
RuntimeException du projet se fait à une frontière applicative pertinente,
sans capturer chaque appel de bibliothèque pour le requalifier.

Vérifier les chemins de succès, d'échec du traitement et d'échec de fermeture.
Vérifier qu'un propriétaire ferme une fois et qu'un emprunteur ne ferme pas la
ressource de l'appelant. Documenter les décisions de propriété en français.

Références : [try-with-resources Java](https://docs.oracle.com/javase/tutorial/essential/exceptions/tryResourceClose.html)
et [use Kotlin](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin/use.html).
