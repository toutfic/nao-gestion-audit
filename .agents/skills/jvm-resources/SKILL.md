---
name: jvm-resources
description: >-
  Ouvrir ou transmettre des ressources fermables Java/Kotlin, utiliser des flux
  InputStream/OutputStream ou I/O, définir leur propriétaire et garantir leur
  fermeture avec try-with-resources, use ou finally sans fermer un flux emprunté.
---

# Ressources et flux Java/Kotlin

Lire le [pattern de propriété des ressources](../../../docs/development/patterns/jvm-resources.md).
Identifier qui ouvre ou acquiert la ressource, qui l'emprunte et si un transfert
de propriété est explicitement prévu. Le propriétaire garantit la fermeture.

En Java, préférer try-with-resources ; en Kotlin, use, pas run. Les méthodes
intermédiaires n'emploient pas ces mécanismes sur un flux emprunté. Examiner
aussi les wrappers, les retours de flux et les usages différés/asynchrones.
Laisser les erreurs et suppressed remonter à la
[frontière d'exception](../jvm-exceptions/SKILL.md), sans catch uniquement pour logger.

| Exemple de contrat | Java | Kotlin |
| --- | --- | --- |
| Ouverture différée avec cession de propriété | [StreamOpener](assets/StreamOpener.java.template) | [StreamOpener](assets/StreamOpener.kt.template) |
| Méthode propriétaire et méthode emprunteuse | [StreamWriterHelper](assets/StreamWriterHelper.java.template) | [StreamWriterHelper](assets/StreamWriterHelper.kt.template) |

Remplacer __PACKAGE__ par le domaine approprié sous com.calinfo.nomapplication.
Ces modèles illustrent la règle, sans imposer leur abstraction à un simple
try-with-resources/use local. Ne pas reprendre un flux déjà ouvert par le
framework dans une factory qui prétendrait en céder la propriété.

Documenter les responsabilités et vérifier les comportements concernés :
fermeture sur succès/exception, absence de fermeture par l'emprunteur et
préservation de l'échec principal si la fermeture échoue aussi.
