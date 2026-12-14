# Conventions partagées du projet

Avant tout développement, lire explicitement le fichier [AGENTS.md](../AGENTS.md) à la racine du dépôt, puis le [catalogue des patterns](../docs/development/patterns/index.md) et les fiches applicables. Ces liens désignent des documents à consulter ; leur contenu n'est pas inclus automatiquement par ce fichier.

Pour du code front, utiliser les [conventions front](../docs/development/patterns/frontend.md)
et la [procédure frontend-development](../.agents/skills/frontend-development/SKILL.md),
y compris hors Angular/RxJS. Elles guident le découpage par domaine, la traduction,
les contrats du back, le pilotage des composants et les erreurs côté client.

Les consignes JVM ci-dessous concernent le back Java/Kotlin avec Spring. Choisir les modèles selon
le langage du module et consulter les [règles Kotlin/Spring](../docs/development/kotlin-spring.md).

À chaque intervention, appliquer la [documentation du code](../docs/development/documentation.md) :
intentions et raisons en français, commentaires maintenus et impacts importants
référencés des deux côtés, sans paraphrase des lignes évidentes.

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
Privilégier config global et réduire les dépendances entre domaines : leur nombre,
leur direction et le contexte requis aident à choisir les frontières.

Avant d'écrire un type, lire le
[pattern des stéréotypes](../docs/development/patterns/jvm-stereotypes.md) et le
[skill jvm-stereotypes](../.agents/skills/jvm-stereotypes/SKILL.md). Déterminer
son rôle réel et adapter son nom ; ne pas forcer de stéréotype sans justification.
Les règles incluent les marqueurs Dto/Resource, Lombok sur les DTO Java et la
frontière Api limitée aux objets Resource, Dto, Controller et Service exposés.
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
