---
name: jvm-events
description: >-
  Publier ou écouter un événement Spring Java/Kotlin avec ApplicationEventPublisher,
  définir son objet dédié et sa méthode on suivie du nom du type, ou modifier
  les contrats et responsabilités entre producteur et listener.
---

# Événements Spring Java/Kotlin

Lire le [pattern des événements](../../../docs/development/patterns/jvm-events.md).
Créer un type dédié avec le suffixe Event ; la méthode d'écoute est on suivi
de son nom complet, par exemple FooEvent et onFooEvent. Ne pas publier des
String/Map génériques en remplacement du contrat spécifique.

| Responsabilité | Java | Kotlin |
| --- | --- | --- |
| Contrat d'événement | [FooEvent](assets/FooEvent.java.template) | [FooEvent](assets/FooEvent.kt.template) |
| Listener vers le service du domaine | [FooListener](assets/FooListener.java.template) | [FooListener](assets/FooListener.kt.template) |
| Producteur avec ApplicationEventPublisher | [FooEventPublisherService](assets/FooEventPublisherService.java.template) | [FooEventPublisherService](assets/FooEventPublisherService.kt.template) |

Adapter les packages sous com.calinfo.nomapplication et les noms Foo selon le
domaine. __EVENT_PACKAGE__ est accessible au producteur et au listener.
__LISTENER_PACKAGE__ peut être interne si son rôle le justifie ; son service
injecté doit rester un contrat accessible. Remplacer __HANDLER_SERVICE_PACKAGE__,
__HANDLER_SERVICE_TYPE__ et __HANDLER_METHOD__ par le traitement réel.

Lorsqu'un listener choisit de traiter ou d'ignorer un événement, tracer cette
décision et les valeurs autorisées en [DEBUG](../../../docs/development/patterns/jvm-logging.md).
Conserver le type de l'événement sans exposer sa charge utile.

Réutiliser les producteurs existants. Examiner l'exécution synchrone/asynchrone
et la transaction réelle au lieu de supposer un après-commit. Les
[erreurs](../jvm-exceptions/SKILL.md) ne doivent pas être silencieuses. La relance
du [scheduler](../java-scheduler/SKILL.md) garde son même point d'entrée proxifié.
Documenter en français les liens producteur/type/listener/service et vérifier
le routage avec les événements réellement publiés.
