# Catalogue des patterns

Ce catalogue relie une intention de développement à la convention du projet. Le consulter avant de coder permet de retrouver les règles même lorsque la demande n'emploie pas le nom technique du composant.

Les [règles de documentation](../documentation.md) s'appliquent à toutes les
interventions : intentions et raisons en français, commentaires maintenus et
références croisées sur les éléments dont l'évolution est liée.

| Besoin exprimé | Pattern à lire | Procédure associée |
| --- | --- | --- |
| Créer un écran, organiser le front par domaine, traduire ses textes, modéliser les appels au back et leurs objets | [Conventions front](frontend.md) | [Skill frontend-development](../../../.agents/skills/frontend-development/SKILL.md) |
| Imbriquer des composants, rafraîchir un panneau précis ou tous les panneaux, permettre un veto avant la confirmation | [Composants front autonomes](frontend-components.md) | [Skill frontend-development](../../../.agents/skills/frontend-development/SKILL.md) |
| Intercepter un échec côté client, le traiter localement ou le déléguer après une action locale | [Erreurs front](frontend-errors.md) | [Skill frontend-development](../../../.agents/skills/frontend-development/SKILL.md) |
| Ouvrir, emprunter ou transmettre un flux/AutoCloseable, garantir sa fermeture en Java/Kotlin | [Ressources fermables](jvm-resources.md) | [Skill jvm-resources](../../../.agents/skills/jvm-resources/SKILL.md) |
| Ajouter ou corriger un schéma/migration Liquibase, versionner les changelogs, séparer tenant/partagé ou préparer le rollback d'un changeset | [Migrations Liquibase](liquibase-migrations.md) | [Skill liquibase-migrations](../../../.agents/skills/liquibase-migrations/SKILL.md) |
| Publier/écouter un événement Spring, définir son type et sa méthode on suivie du nom de l'objet en Java/Kotlin | [Événements](jvm-events.md) | [Skill jvm-events](../../../.agents/skills/jvm-events/SKILL.md) |
| Produire un contenu multilingue côté back JVM, transmettre un code et ses paramètres au client ou traduire un contenu sans front | [Internationalisation JVM](jvm-i18n.md) | [Skill jvm-i18n](../../../.agents/skills/jvm-i18n/SKILL.md) |
| Choisir ou déplacer un type, structurer un domaine métier/technique ou ses sous-domaines, séparer contrats/impl, organiser lectures/écritures ou réduire les dépendances Java/Kotlin | [Domaines et packages](jvm-packages.md) | [Skill jvm-packages](../../../.agents/skills/jvm-packages/SKILL.md) |
| Créer une exception ou sous-classe, traiter un échec ou une alternative, localiser une erreur métier, définir les logs/handlers HTTP ou de fond et le rollback Java/Kotlin | [Exceptions, logs et transactions](jvm-exceptions.md) | [Skill jvm-exceptions](../../../.agents/skills/jvm-exceptions/SKILL.md) |
| Créer ou renommer une classe, définir son rôle, un DTO, une ressource ou un objet de frontière API en Java/Kotlin | [Stéréotypes et nommage](jvm-stereotypes.md) | [Skill jvm-stereotypes](../../../.agents/skills/jvm-stereotypes/SKILL.md) |
| Créer ou modifier un contrôleur, un service, un CRUD, une conversion Resource/Dto vers Entity, une transaction métier ou la cohérence des méthodes et URL Java/Kotlin | [Contrôleurs, services et CRUD](jvm-services.md) | [Skill jvm-services](../../../.agents/skills/jvm-services/SKILL.md) |
| Définir une URL/version d'API, les verbes et statuts HTTP, une composante ou ressource autonome, une liste start/limit ou un filtre de relation Java/Kotlin | [URL, HTTP et pagination](jvm-rest-api.md) | [Skill jvm-rest-api](../../../.agents/skills/jvm-rest-api/SKILL.md) |
| Créer ou modifier un scheduler Java ou Kotlin avec Spring, un cron, une tâche périodique, une relance nocturne ou une synchronisation récurrente | [Schedulers Java/Kotlin](java-scheduler.md) | [Skill java-scheduler](../../../.agents/skills/java-scheduler/SKILL.md) |
| Créer ou modifier une tâche Java ou Kotlin avec Spring asynchrone, lancer un traitement en arrière-plan avec un résultat suivi par Future, utiliser @Async ou configurer son exécuteur | [Tâches asynchrones Java/Kotlin](java-async.md) | [Skill java-async](../../../.agents/skills/java-async/SKILL.md) |

## Précisions pour les développements JVM

La classification sémantique précède l'écriture d'un type, y compris dans un
développement de scheduler ou de tâche asynchrone. Elle n'impose pas un suffixe
générique à une classe sans stéréotype pertinent.
Choisir aussi son domaine et les dépendances utiles avant de coder. La structure
se répète récursivement dans les domaines métier et techniques ; aucun extérieur
ne dépend de impl. Le nombre de liens entre domaines contribue au découpage,
en cherchant une compréhension locale avec le moins de contexte extérieur possible.
La distinction ressource/composante dépend d'abord du cycle de vie métier dans
le SI, selon l'exemple Personne/Adresse consigné dans le pattern des stéréotypes.

Les mêmes règles s'appliquent aux deux langages ; sélectionner les modèles selon
le module cible. Les [règles Kotlin/Spring](../kotlin-spring.md) précisent leur
adaptation. Les noms de fichiers et de skills préfixés java sont conservés pour
maintenir les liens existants ; leur périmètre couvre Java et Kotlin.

Pour le pattern scheduler, vérifier d'abord si le mécanisme de planification, de verrouillage et de supervision existe réellement. Le [guide du premier scheduler](../../../.agents/skills/java-scheduler/references/first-scheduler.md) traite l'installation et les éléments manquants ; la fiche décrit aussi l'ajout d'un scheduler à une infrastructure existante.

Pour le pattern asynchrone, vérifier l'activation Spring et l'exécuteur déjà
présents. Le skill fournit les modèles de méthode et de configuration à intégrer.

Pour les contrôleurs et services, examiner les responsabilités et les noms déjà
retenus. Le contrôleur reçoit les objets typés et délègue hors transaction ; le
service porte le métier et ses transactions utiles. Les modèles Java/Kotlin
illustrent un CRUD complet et des convertisseurs sans injection ni métier.

Pour les routes et listes, appliquer aussi le contrat HTTP et pagination :
version, minuscules/tirets, cycle de vie propre ou composante dépendante,
verbes/statuts et DynamicListDto avec lot demandé et total filtré.

Lorsqu'un nouveau pattern est adopté, ajouter ici ses cas d'utilisation et un lien vers sa fiche de référence. Créer un skill associé seulement si une procédure spécifique apporte une aide utile au développement.

Les traitements d'erreur suivent la fiche exceptions dans tous ces développements :
quatre bases RuntimeException extensibles, handlers centralisés, codes métier
traduisibles, logs sans doublons et aucun échec de fond silencieux. Le catch local
reste ciblé et son effet transactionnel est vérifié.
