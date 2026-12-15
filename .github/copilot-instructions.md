# Conventions partagées du projet

Avant tout développement, lire explicitement le fichier [AGENTS.md](../AGENTS.md) à la racine du dépôt, puis le [catalogue des patterns](../docs/development/patterns/index.md) et les fiches applicables. Ces liens désignent des documents à consulter ; leur contenu n'est pas inclus automatiquement par ce fichier.

Pour du code front, utiliser les [conventions front](../docs/development/patterns/frontend.md)
et la [procédure frontend-development](../.agents/skills/frontend-development/SKILL.md),
y compris hors Angular/RxJS. Elles guident le découpage par domaine, la traduction,
les contrats du back, le pilotage des composants et les erreurs côté client.

Même en intervenant d'un seul côté, comparer les [domaines métier communs](../docs/development/patterns/jvm-packages.md#domaines-communs-au-front-et-au-back)
et conserver leur nom et leur périmètre au front et au back.
Regrouper TypeScript, HTML, CSS ou SCSS et le pilotage externe éventuel
dans [le dossier du composant](../docs/development/patterns/frontend.md#un-dossier-par-composant).
Placer le service d'accès au back et ses modèles dans `service/` du domaine.
Choisir `View`, `Form` ou `List` selon le rôle principal et nommer de façon
homogène les composants qui ont le même rôle.

Les consignes JVM ci-dessous concernent le back Java/Kotlin avec Spring. Choisir les modèles selon
le langage du module et consulter les [règles Kotlin/Spring](../docs/development/kotlin-spring.md).

Pour toute signature, préférer les interfaces standard adaptées aux paramètres,
retours et dépendances injectées. Les types concrets restent au point de
construction. Les exemples de méthodes et de tri ne fixent aucune convention
générale de nom ou d'ordre.

En Java et Kotlin, annoter systématiquement chaque classe qui journalise
avec `@Slf4j` et utiliser `log` sans déclarer de champ manuel. Vérifier la
[génération par Lombok](../docs/development/kotlin-spring.md#loggers-java-et-kotlin)
dans le module concerné.

En développement et en revue, appliquer les [règles DEBUG](../docs/development/patterns/jvm-logging.md).
Tracer dans la classe responsable chaque décision importante, le chemin retenu
et les valeurs non sensibles qui le justifient. Couvrir le cas nominal, les
alternatives, les opérations ignorées et les retours anticipés. Utiliser des
messages paramétrés et résumer les lots sans coût de lecture supplémentaire.

À chaque intervention front ou back, appliquer les [règles de documentation](../docs/development/documentation.md).
Écrire en français pour un nouvel arrivant ou une IA sans historique.
Expliquer les responsabilités en Javadoc, KDoc ou JSDoc et le pourquoi des
décisions non évidentes par des commentaires `//` au point de décision.
Relier les classes et méthodes qui collaborent des deux côtés du contrat.
Préciser ce qu'elles échangent, pourquoi et ce qui dépend de cette convention.
En revue, suivre ces liens, compléter les explications manquantes et corriger
les commentaires obsolètes sans paraphraser le code.

Pour les ressources fermables, lire le [pattern](../docs/development/patterns/jvm-resources.md)
et le [skill jvm-resources](../.agents/skills/jvm-resources/SKILL.md). Celui qui
ouvre ferme, l'emprunteur ne ferme pas ; Java try-with-resources, Kotlin use.

Pour les migrations, lire le [pattern Liquibase](../docs/development/patterns/liquibase-migrations.md)
et le [skill associé](../.agents/skills/liquibase-migrations/SKILL.md). Masters
locaux, scopes tenant/partagé séparés, migrations appliquées immuables ; ajout
d'include permis dans les masters sans réécriture des références. XML déclaratif
prioritaire, changesets cohérents, rollback par changeset et versions selon les
déploiements réels, sans contournement des checksums.

Pour les événements, lire le [pattern](../docs/development/patterns/jvm-events.md)
et le [skill jvm-events](../.agents/skills/jvm-events/SKILL.md). Objet spécifique
et listener on suivi du nom complet du type, par exemple onFooEvent.

Pour les contenus utilisateur produits par le back JVM, lire le [pattern i18n](../docs/development/patterns/jvm-i18n.md)
et le [skill jvm-i18n](../.agents/skills/jvm-i18n/SKILL.md). Privilégier code et
arguments publics vers le client ; traduction backend pour les destinations
sans front seulement. Aucune phrase dans une langue fixe ni diagnostic brut
dans les réponses d'erreur destinées au client.

Avant de choisir l'emplacement d'un type ou une dépendance, lire le
[pattern des packages](../docs/development/patterns/jvm-packages.md) et le
[skill jvm-packages](../.agents/skills/jvm-packages/SKILL.md). Domaines anglais
sous com.calinfo.nomapplication, récursifs à tout niveau métier ou technique,
sans sous-packages artificiels. Les contrats sont visibles, les détails dans
impl ; aucun extérieur ne dépend de ce périmètre interne. Entités et repositories
de lecture sont hors impl, repositories d'écriture internes appelés via services.
Privilégier une configuration globale et réduire les dépendances entre domaines.
Leur nombre, leur direction et le contexte requis aident à choisir les frontières.

Garder `Dto`, `Resource<T>` et `DynamicListDto` ensemble dans le package partagé,
par exemple common, et les quatre exceptions de base, dont BusinessException,
dans un package global comme common.exception.

Pour la [persistance métier](../docs/development/patterns/jvm-repositories.md),
identifier l'entité et relire le repository sans ses appels. Les critères, le
résultat et le tri doivent être compréhensibles sur place. Passer uniquement
des valeurs et les bornes de pagination. Proscrire les prédicats, les filtres
opaques, les DTO à champs conditionnels et le tri transmis par l'appelant,
même via `Pageable`. Toute méthode paginée d'un repository Spring Data
déclare l'interface `Pageable`, quels que soient les filtres et le tri métier.
Le service construit une pagination sans tri et garde son adaptateur interne.
Privilégier les méthodes dérivées Spring Data JPA.
Réserver `@Query` aux cas justifiés où la dérivation ne suffit pas. Seuls des
fragments JPQL/HQL constants locaux peuvent être assemblés. Retourner des
entités complètes. Justifier tout recours exceptionnel au SQL natif ou aux
projections DTO.

Avant d'écrire un type, lire le
[pattern des stéréotypes](../docs/development/patterns/jvm-stereotypes.md) et le
[skill jvm-stereotypes](../.agents/skills/jvm-stereotypes/SKILL.md). Déterminer
son rôle réel et adapter son nom ; ne pas forcer de stéréotype sans justification.
Utiliser Lombok Getter/Setter sans Data pour les DTO Java. Le front interne
utilise FooController, FooResource et FooDto, même avec Swagger ou ReDoc.
Réserver ApiController, ApiResource, ApiDto et l'éventuel ApiService aux
contrats publiés pour des applications tierces hors de notre contrôle.
Une classe implémentant une interface peut se terminer par Impl après son
stéréotype, pour tout rôle pertinent : ServiceImpl, ComponentImpl, BuilderImpl,
FactoryImpl, etc. Une classe concrète sans interface reste possible ; le couple
interface/implémentation n'est pas obligatoire. Il devient nécessaire pour un
service caché dans impl et consommé à l'extérieur ; une classe concrète publique
ne peut pas conserver une dépendance à un repository interne impl.
Un Converter n'est pas une classe injectée : ne pas en faire un bean injectable
et ne pas l'injecter comme dépendance, en Java comme en Kotlin.
Un ApiService n'est créé que si une responsabilité propre à cette frontière le
nécessite ; la règle de nommage ne rend pas cette couche obligatoire. Réutiliser
directement un service métier lorsqu'il couvre déjà le cas d'usage.
Qualifier une Resource par son cycle de vie métier propre dans le SI avant
d'ajouter son identifiant ; ne pas déduire ce rôle d'une clé de base ou d'une URL.

Pour les exceptions, captures, logs d'erreur, alternatives et rollback, lire le
[pattern des exceptions](../docs/development/patterns/jvm-exceptions.md) et le
[skill jvm-exceptions](../.agents/skills/jvm-exceptions/SKILL.md). Quatre bases
RuntimeException extensibles : BusinessException, TechnicalException, ErrorException
(branche normalement impossible, sans arrêt automatique) et ApplicationSecurityException.
Codes métier traduisibles, handlers centralisés et captures locales seulement
pour une alternative réelle ou une traduction nécessaire. DEBUG avec exception ;
récupération DEBUG avec exception + WARN message seul ; ERROR avec exception sans
DEBUG redondant. Couvrir aussi scheduler et Async/Future, conserver les secrets
hors des traces et le rollback par défaut des erreurs propagées. Un catch ne
répare pas une transaction rollback-only.

Journaliser dans la classe qui traite l'exception, avec son propre logger.
Éviter tout intermédiaire qui attribue les traces à une classe unique.
Conserver l'origine de la pile pour filtrer les exceptions reçues par un
même handler et dédupliquer les échecs sans log supplémentaire.

Une demande de traitement Java ou Kotlin récurrent, périodique ou nocturne relève du [pattern scheduler](../docs/development/patterns/java-scheduler.md), même sans le mot « scheduler ». Dans ce cas, lire aussi le [skill java-scheduler](../.agents/skills/java-scheduler/SKILL.md) avant de modifier le code.

Pour un contrôleur, un service, un CRUD, une conversion Resource/Dto vers Entity
ou une frontière transactionnelle, lire le
[pattern des services](../docs/development/patterns/jvm-services.md) et le
[skill jvm-services](../.agents/skills/jvm-services/SKILL.md). Le contrôleur est
hors transaction, sans métier ni repository ; il reçoit des objets typés via
Spring puis délègue au service. Le service porte les règles métier et les
transactions utiles ; ses Converter copient les propriétés sans métier ni
injection et sont instanciés directement.

Conserver un vocabulaire homogène dans les couches et les URL : opérations
applicatives create/read/update/delete, initialisation init ou init suivi de
l'objet selon le choix retenu, routes current cohérentes entre ressources.
Respecter les signatures des bibliothèques et les contrats déjà publiés ; ne
pas lancer un renommage général hors périmètre.

Dans les URL, chaque nom de ressource est toujours au pluriel, même pour
un objet unique et à chaque niveau d'une route imbriquée. Exemple pour une
adresse précise `/api/v1/contacts/{contact-id}/addresses/{address-id}`.
Déclarer la collection une seule fois sur la classe via `@RequestMapping`,
sauf exception justifiée. Garder les chemins de méthode relatifs. Inclure
le segment `exposed` uniquement et systématiquement pour un contrat tiers,
par exemple `/api/v1/exposed/foos`.

Pour les routes de contrôleurs, les statuts HTTP, les composantes ou les listes,
lire le [pattern URL et pagination](../docs/development/patterns/jvm-rest-api.md)
et le [skill jvm-rest-api](../.agents/skills/jvm-rest-api/SKILL.md). Routes en
anglais/minuscules/tirets, version /api/v1 recommandée, composantes via le parent,
ressources autonomes avec leurs routes. Les opérations list de contrôleur/service
retournent DynamicListDto avec data paginé et count total filtré ; start est un
décalage exact, limit positif et borné. Pagination ordinaire en 200, création
en 201, suppression sans corps en 204 ; respecter les autres statuts du pattern.

Une demande de tâche Java ou Kotlin asynchrone relève du
[pattern asynchrone](../docs/development/patterns/java-async.md). Lire le
[skill java-async](../.agents/skills/java-async/SKILL.md), qui décrit la méthode
publique @Async retournant Future<Boolean> et son exécuteur configurable.

Appliquer le parcours adapté à l'état réel du projet : installer le mécanisme complet pour le premier scheduler, réutiliser l'infrastructure complète pour les suivants, ou compléter une installation partielle. Les décisions techniques et les validations restent décrites dans les références communes afin d'éviter leur duplication entre assistants.
