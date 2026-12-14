# Pattern : événements Spring Java/Kotlin

## Un objet spécifique par événement

Chaque événement publié avec ApplicationEventPublisher est représenté par un
type dédié à sa signification. Ne pas publier une String, une Map générique ou
un objet métier détourné comme événement pour éviter de définir ce contrat.
Choisir le suffixe Event selon les [stéréotypes](jvm-stereotypes.md).

Le type porte les données nécessaires au traitement. Préférer un état stable
et explicite à une référence implicite au contexte du thread ou à une entité
mutable dont la durée de vie transactionnelle serait ambiguë. Ne pas inventer
un payload complet si une identité ou quelques valeurs suffisent.

## Méthode d'écoute : on suivi du nom complet du type

Le nom de la méthode est **on + nom exact de l'objet événement**. Par exemple,
FooEvent est traité par onFooEvent. Si le type s'appelle Foo, la méthode est
onFoo ; avec la convention de suffixe du projet, le modèle utilise FooEvent.
Conserver cette règle dans les deux langages et pour les listeners modifiés.

Le listener reçoit le type dédié, avec EventListener ou le mécanisme adapté au
contrat du projet. Il route vers le service approprié, sans dupliquer le métier,
les accès aux repositories ou une gestion d'erreur locale pour logger.

## Placement, exécution et erreurs

Le contrat Event reste accessible à ses producteurs et consommateurs. Placer
le listener selon son rôle et les [frontières de packages](jvm-packages.md) ;
il peut être un détail interne. L'appelant publie le contrat sans importer un
listener caché. Les modèles de cette fiche ne nécessitent pas de classe de base
ApplicationEvent : un objet spécifique convient à la publication Spring.

La publication n'implique pas automatiquement une exécution asynchrone ni un
traitement après commit. Examiner le multicaster, les annotations et les
transactions réellement présents. Lorsque le besoin impose après-commit ou
asynchronisme, le documenter et configurer explicitement le mécanisme approprié,
en suivant les [règles Async](java-async.md) et les
[règles d'exceptions](jvm-exceptions.md). Ne pas perdre les erreurs des listeners.

Pour la relance healthcheck, conserver le chemin événement → listener → même
point d'entrée proxifié du scheduler portant les trois annotations. Le nom
onHealthcheckEvent du modèle respecte cette convention ; la règle de nommage
ne change ni le verrou, ni la synchronisation, ni la frontière transactionnelle.

## Modèles

Les [modèles Java/Kotlin](../../../.agents/skills/jvm-events/SKILL.md) montrent
FooEvent, FooListener et un producteur FooEventPublisherService. fooId est une
donnée illustrative, pas une obligation d'identifiant sur tous les événements.
Le service consommateur et sa responsabilité sont ceux du domaine cible.
Réutiliser un producteur existant plutôt qu'ajouter une couche sans besoin.

Documenter l'intention de l'événement, ses producteurs/consommateurs et les
contraintes de moment d'exécution utiles. Tester le routage réel avec Spring
et les erreurs concernées, sans présenter le nom de méthode comme preuve de
bonne exécution. Voir aussi la [documentation du code](../documentation.md).

Référence : [publication et écoute d'événements Spring](https://docs.spring.io/spring-framework/reference/core/beans/context-introduction.html#context-functionality-events).
