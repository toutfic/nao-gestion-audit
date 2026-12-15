# NAO Audit Workspace

Run `./codespace/run` from the repository root and open port **8080**. The launch guide explains how to access the seven fictional accounts in a private Codespace or on a local machine.

[Production deployment and recovery](deployment/README.md) · [User guide](docs/user-guide.md) · [Portfolio administration](docs/portfolio-management.md) · [Training installation](codespace/README.md) · [Audit workflow](docs/audit-workflow.md) · [BPMN models](docs/workflows.bpmn)

## DevopsTeam — patterns et code intégrables

Ce dossier contient les consignes et le code nécessaires pour appliquer les
patterns de développement dans un projet. Ils couvrent le choix des stéréotypes
et le nommage des types, les domaines et leurs packages, les contrôleurs et services CRUD, ainsi que les schedulers
Java/Kotlin avec Spring (planification, verrou partagé, suivi distant et relance par événement)
et les tâches asynchrones (méthodes @Async avec Future<Boolean> et exécuteur dédié).

Côté front, les [conventions de développement](docs/development/patterns/frontend.md)
guident l'organisation des domaines, les textes multilingues, les contrats avec
le back, l'autonomie des composants et le traitement des erreurs, quel que soit le framework.

**Le mécanisme healthcheck est fourni en sources dans ce dossier.** Le projet
cible n'a besoin de connaître aucun autre projet applicatif ni bibliothèque
privée. Le skill guide l'intégration de ce code pour le premier scheduler, puis
la réutilisation de l'installation pour les suivants.

Les règles du back JVM sont communes aux deux langages. Les ressources
contiennent des modèles Java et Kotlin ; l'agent utilise ceux du module cible.
Les noms historiques java-scheduler et java-async sont conservés pour préserver
les liens, mais les deux compétences couvrent également Kotlin.

Appliquer la [portabilité des contrats](AGENTS.md#portabilité-des-contrats)
à toutes les signatures. Pour les modèles qui journalisent, vérifier la
[génération de `log` par `@Slf4j`](docs/development/kotlin-spring.md#loggers-java-et-kotlin)
en Java et Kotlin avant intégration. Les [traces DEBUG](docs/development/patterns/jvm-logging.md)
doivent permettre de retrouver les branches suivies et les valeurs qui ont
motivé les décisions, y compris dans un traitement réussi.

## Contenu

| Élément | Rôle |
| --- | --- |
| [AGENTS.md](AGENTS.md) | Faire découvrir les patterns applicables avant de coder. |
| [Catalogue](docs/development/patterns/index.md) | Relier l'intention demandée au bon pattern. |
| [Développement front](docs/development/patterns/frontend.md) et [skill associé](.agents/skills/frontend-development/SKILL.md) | Aligner les domaines métier avec le back, organiser les composants par rôle, réunir services d'accès et modèles dans `service/` par domaine et traduire les textes. |
| [Composants autonomes](docs/development/patterns/frontend-components.md) | Piloter une instance ou toutes les instances d'un même composant et permettre un veto avant une action. |
| [Erreurs front](docs/development/patterns/frontend-errors.md) | Traiter un échec de façon centralisée ou locale, avec délégation explicite si nécessaire. |
| [Documentation du code](docs/development/documentation.md) | Expliquer en français les décisions dans le code et les liens entre classes des deux côtés pour faciliter la reprise par un humain ou une IA. |
| [Ressources fermables](docs/development/patterns/jvm-resources.md) et [skill jvm-resources](.agents/skills/jvm-resources/SKILL.md) | Définir qui ouvre/ferme, employer try-with-resources ou use et préserver les flux empruntés. |
| [Migrations Liquibase](docs/development/patterns/liquibase-migrations.md) et [skill associé](.agents/skills/liquibase-migrations/SKILL.md) | Masters locaux, versions selon les déploiements, migrations immuables, XML déclaratif et rollback par changeset, avec exemples mono/multi-tenant. |
| [Événements](docs/development/patterns/jvm-events.md) et [skill jvm-events](.agents/skills/jvm-events/SKILL.md) | Créer un objet dédié, publier avec Spring et écouter via on suivi du nom complet du type. |
| [Internationalisation](docs/development/patterns/jvm-i18n.md) et [skill jvm-i18n](.agents/skills/jvm-i18n/SKILL.md) | Privilégier code+arguments vers le client ; traduire côté serveur les destinations sans front. |
| [Domaines et packages](docs/development/patterns/jvm-packages.md) et [skill jvm-packages](.agents/skills/jvm-packages/SKILL.md) | Structurer récursivement les domaines sous com.calinfo.nomapplication, isoler impl et réduire les dépendances ; séparer repositories de lecture exposés et écritures internes. |
| [Repositories et persistance](docs/development/patterns/jvm-repositories.md) et [skill jvm-services](.agents/skills/jvm-services/SKILL.md) | Comprendre la requête et son tri sans lire l'appelant. Utiliser `Pageable` sans tri. Privilégier les méthodes dérivées Spring Data JPA et les entités complètes. Justifier chaque `@Query`, projection DTO ou recours exceptionnel au SQL natif. |
| [Exceptions, logs et transactions](docs/development/patterns/jvm-exceptions.md) et [skill jvm-exceptions](.agents/skills/jvm-exceptions/SKILL.md) | Appliquer les quatre bases RuntimeException, les codes traduisibles et les handlers centraux. Journaliser par classe en gardant l'origine des erreurs HTTP et des tâches de fond identifiable. |
| [Stéréotypes et nommage](docs/development/patterns/jvm-stereotypes.md) et [skill jvm-stereotypes](.agents/skills/jvm-stereotypes/SKILL.md) | Identifier le rôle de chaque type, le cycle de vie d'une ressource ou d'une composante, son suffixe anglais, ses marqueurs et sa frontière Api. |
| [Contrôleurs, services et CRUD](docs/development/patterns/jvm-services.md) et [skill jvm-services](.agents/skills/jvm-services/SKILL.md) | Répartir les responsabilités, garder le contrôleur hors transaction et sans métier, définir les transactions utiles et les conversions sans injection. |
| [Modèles CRUD Java/Kotlin](.agents/skills/jvm-services/SKILL.md#modèles-java-et-kotlin) | Intégrer un exemple corrigé dans le langage du module, avec méthodes et URL homogènes, création 201 et liste paginée. |
| [URL, HTTP et pagination](docs/development/patterns/jvm-rest-api.md) et [skill jvm-rest-api](.agents/skills/jvm-rest-api/SKILL.md) | Versionner les URL en minuscules avec des tirets, toujours nommer les ressources au pluriel, distinguer composantes et ressources autonomes et appliquer les verbes et statuts HTTP. |
| [Enveloppe et adaptation de pagination Java/Kotlin](.agents/skills/jvm-services/SKILL.md#modèles-java-et-kotlin) | Retourner DynamicListDto avec data et count total, conserver le décalage exact start et borner limit. |
| Marqueurs [Dto Java](.agents/skills/jvm-stereotypes/assets/Dto.java.template), [Resource Java](.agents/skills/jvm-stereotypes/assets/Resource.java.template), [Dto Kotlin](.agents/skills/jvm-stereotypes/assets/Dto.kt.template), [Resource Kotlin](.agents/skills/jvm-stereotypes/assets/Resource.kt.template) | Intégrer les contrats corrigés dans le langage du module. |
| [Ressource Kotlin sur contrat Java](.agents/skills/jvm-stereotypes/assets/ExampleResourceInterop.kt.template) | Conserver les accesseurs JVM sans collision de propriétés. |
| [Adaptation Kotlin/Spring](docs/development/kotlin-spring.md) | Choisir le langage, préserver les proxys et raccorder le code JVM embarqué. |
| [Pattern scheduler](docs/development/patterns/java-scheduler.md) | Définir les règles du traitement planifié. |
| [Skill java-scheduler](.agents/skills/java-scheduler/SKILL.md) | Guider installation, complément ou réutilisation. |
| [Pattern asynchrone](docs/development/patterns/java-async.md) et [skill java-async](.agents/skills/java-async/SKILL.md) | Définir les méthodes @Async retournant Future<Boolean> et leur ThreadPoolTaskExecutor, réglé par le développeur. |
| [Modèle de tâche asynchrone](.agents/skills/java-async/assets/AsyncService.java.template), [configuration](.agents/skills/java-async/assets/AsyncConfiguration.java.template) et [paramètres](.agents/skills/java-async/assets/examples/application-example.yml) | Intégrer le point d'entrée et son exécuteur sans dépendance applicative privée. |
| [Tâche asynchrone Kotlin](.agents/skills/java-async/assets/AsyncService.kt.template) et [configuration Kotlin](.agents/skills/java-async/assets/AsyncConfiguration.kt.template) | Appliquer le même contrat Async et Future<Boolean> dans le langage du module. |
| [Kit Java autonome](.agents/skills/java-scheduler/assets/healthcheck-support/pom.xml) | Livrer annotation, aspect, traces d'exécution, client HTTP, registre JDBC, manager, contrôleur, configuration, SQL et tests. |
| [Guide d'intégration](.agents/skills/java-scheduler/references/first-scheduler.md) | Intégrer concrètement ces sources dans le projet cible. |
| [Plan du code](.agents/skills/java-scheduler/references/implementation.md) | Retrouver les responsabilités et points d'adaptation. |
| [Modèle de scheduler](.agents/skills/java-scheduler/assets/Scheduler.java.template), [listener](.agents/skills/java-scheduler/assets/HealthcheckListener.java.template) et [identifiants](.agents/skills/java-scheduler/assets/HealthcheckValue.java.template) | Raccorder le métier du projet. |
| [Modèle de service transactionnel](.agents/skills/java-scheduler/assets/TransactionalService.java.template) | Porter une transaction métier dans un bean distinct ; le scheduler reste hors transaction. |
| [Scheduler Kotlin](.agents/skills/java-scheduler/assets/Scheduler.kt.template), [listener Kotlin](.agents/skills/java-scheduler/assets/HealthcheckListener.kt.template), [identifiants Kotlin](.agents/skills/java-scheduler/assets/HealthcheckValue.kt.template) et [service transactionnel Kotlin](.agents/skills/java-scheduler/assets/TransactionalService.kt.template) | Conserver verrou, traces et frontières transactionnelles avec une syntaxe Kotlin native. |
| [Entrée Copilot](.github/copilot-instructions.md) | Utiliser les mêmes règles depuis cet assistant. |

## Intégrer ce dossier

1. Fusionner les consignes et ressources à la racine du projet cible, y compris
   les dossiers cachés .agents et .github. Préserver les instructions existantes.
2. Conserver le README du projet cible ; le présent document peut être rangé
   dans sa documentation. Ne pas remplacer automatiquement une fiche ou un skill
   du même nom.
3. Versionner ces fichiers avec le code. Les autres développeurs récupèrent
   règles et sources en tirant le dépôt ; aucune installation globale du skill
   n'est nécessaire.
4. Ouvrir l'assistant sur ce projet. Pour le premier scheduler, il intègre les
   sources du kit dans l'application, adapte les packages, les dépendances
   standard, les migrations et la configuration.
5. Pour un ajout suivant, il conserve le mécanisme et raccorde le nouveau job.

Les coordonnées Maven du kit ne sont pas une dépendance à installer dans le
projet cible. Son POM est un banc de compilation autonome des sources livrées.
La base vérifiée est Java 17 / Spring Boot 3.3.5 / ShedLock 5.13.0 ; l'agent
l'adapte aux versions du projet au lieu d'imposer une mise à niveau.

Les namespaces génériques du banc healthcheck ne sont pas ceux à intégrer dans
l'application. Adapter ses sources sous com.calinfo.nomapplication selon le
pattern des packages et la carte d'intégration du guide. Les activations restent
lisibles dans config et les détails internes sont découverts sans importer impl
depuis un autre domaine.

## Vérifier le code et la découverte

Depuis le dossier
**.agents/skills/java-scheduler/assets/healthcheck-support**, lancer **mvn test**.
La supervision et la base des tests sont locales ou simulées ; aucune clé réelle
n'est requise. Le schéma SQL du kit n'est pas exécuté automatiquement dans une
application cible : il doit rejoindre ses migrations.

Dans un nouveau chat sur le projet cible, demander par exemple :

> Sans modifier le code, prépare une relance des factures chaque nuit. Indique
> le pattern applicable, les sources embarquées à intégrer et les composants déjà
> présents à réutiliser.

La réponse doit s'appuyer sur le contenu de ce dépôt, sans demander d'aller
chercher du code dans un autre projet.

La sélection implicite d'un skill dépend de l'assistant. Les instructions
générales imposent donc aussi sa lecture pour un traitement périodique Java ou Kotlin.
Les tests du projet vérifient les comportements au-delà des seules consignes.
Le choix du stéréotype est demandé avant l'écriture de chaque type. Les autres
ressources du skill jvm-stereotypes comprennent les exemples DTO/Resource,
wrappers et builders dans les deux langages.
Le front de l'application utilise les types du domaine, même si Swagger ou
ReDoc documente ses routes. Le marqueur `Api` et le segment `exposed` identifient
les contrats publiés pour des applications tierces hors de notre contrôle.
Un `ApiService` reste facultatif selon l'orchestration nécessaire.

Pour une tâche asynchrone, suivre le skill java-async : les modèles se trouvent
dans ses propres ressources. Le développeur ajuste les capacités d'exécution
dans la configuration du projet cible.

Pour un contrôleur ou un service, suivre le skill jvm-services. Ses modèles
Java/Kotlin illustrent create/read/update/delete, des entrées HTTP typées et
un Converter instancié directement. Les règles métier de l'exemple sont à adapter
au domaine. Le duo interface/implémentation reste facultatif en général ; dans
ce CRUD, le repository d'écriture caché impose le contrat public FooService.
Dans cet exemple pour le front, FooController porte `/api/v1/foos` au niveau de la classe.
Le pattern précise aussi l'homogénéité des verbes d'opération et des URL.

Les routes et listes suivent le skill jvm-rest-api : les composantes restent
adressées via le parent, les ressources autonomes possèdent leurs routes et les
relations plusieurs-à-plusieurs passent par des listes filtrées. Les modèles
CRUD incluent une création 201 avec Location et une liste toujours paginée.
Les précisions HTTP des captures (206 réservé aux requêtes Range, 500 possible
sur incident imprévu) sont conservées dans la fiche sans dépendance aux images.

Les exceptions suivent le skill jvm-exceptions. Les sources des quatre bases,
handlers et frontières de fond sont embarquées en Java/Kotlin, avec des codes et arguments
publics transmis au client pour traduction. Les modèles CRUD spécialisent BusinessException
et les modèles Async utilisent le traitement central avant que l'échec ne soit
stocké dans le Future. ErrorException décrit une branche supposée impossible,
sans arrêt automatique. Les règles de rollback et les limites des alternatives
sont consignées dans la fiche.

Les ressources, migrations et événements disposent de leurs fiches et modèles.
La documentation des intentions et des impacts s'applique à toute intervention.
Les traductions serveur sont optionnelles pour les canaux sans front, avec une
locale explicite ; les catalogues de codes d'erreur illustrent le contrat client.
