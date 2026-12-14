# Pattern : migrations Liquibase

## Portée et invariant

Ce pattern vaut pour les applications Java et Kotlin : les ressources Liquibase
XML suivent le même contrat dans les deux langages. Réutiliser la version, les
dossiers et le mécanisme de lancement du projet ; ne pas ajouter un second
migrateur ni modifier un autre outil de migration sans besoin explicite.

**Le retour arrière est conçu par changeset, pas par livrable entier.** Un
changeset représente une modification cohérente ; l'échec d'un changeset ne doit
pas être présenté comme annulant automatiquement les précédents déjà appliqués.

## Un master local par contenu connu

Chaque répertoire possède un master local qui connaît ses fichiers. Depuis
l'extérieur, on inclut son master, jamais directement ses migrations profondes.
Le master racine connaît les versions ; celui d'une version connaît son contenu.
Un master de version n'inclut pas toutes les versions, son parent ni lui-même.

Les includes sont **explicites et ordonnés**, avec
`relativeToChangelogFile="true"`. L'ordre tient compte des dépendances : une
table de référence précède celle qui lui ajoute une clé étrangère. Ne pas
remplacer cet ordre par un includeAll dépendant des noms triés.

### Application sans multi-tenant

```text
db/changelog/
├── changelog-master.xml
├── v1.0/
│   ├── changelog-master.xml
│   ├── create-contact-status-table.xml
│   └── create-contact-table.xml
└── v1.1/
    ├── changelog-master.xml
    └── add-contact-external-reference.xml
```

La racine inclut uniquement les deux masters de version, dans cet ordre. Chaque
version inclut ses propres fichiers aux noms anglais et explicites. Les numéros
v1.0/v1.1 sont **illustratifs**, pas une déduction de l'historique du projet cible.
Le [modèle complet mono-tenant](../../../.agents/skills/liquibase-migrations/assets/single-tenant/changelog-master.xml)
contient des XML réels et leurs retours arrière.

### Application multi-tenant

domain contient les migrations propres à chaque tenant. generic contient les
migrations partagées, par exemple le schéma public du projet.

```text
db/changelog/
├── changelog-domain-master.xml
├── changelog-generic-master.xml
├── v1.0/
│   ├── changelog-domain-master.xml
│   ├── changelog-generic-master.xml
│   ├── domain/
│   │   ├── changelog-master.xml
│   │   ├── create-contact-status-table.xml
│   │   └── create-contact-table.xml
│   └── generic/
│       ├── changelog-master.xml
│       ├── create-country-table.xml
│       └── create-region-table.xml
└── v1.1/
    ├── changelog-domain-master.xml
    ├── changelog-generic-master.xml
    ├── domain/
    │   ├── changelog-master.xml
    │   └── add-contact-external-reference.xml
    └── generic/
        ├── changelog-master.xml
        └── add-region-external-reference.xml
```

**Adaptation des versions contenant deux périmètres :** chaque répertoire
domain/generic conserve son changelog-master.xml. Le répertoire de version
expose deux relais locaux, changelog-domain-master.xml et
changelog-generic-master.xml. Chacun inclut uniquement le master de son propre
périmètre. Les racines globales incluent ces relais de version, sans connaître
les fichiers de migration.

Ainsi, la [racine domain](../../../.agents/skills/liquibase-migrations/assets/multi-tenant/changelog-domain-master.xml)
n'inclut aucun contenu generic, et la
[racine generic](../../../.agents/skills/liquibase-migrations/assets/multi-tenant/changelog-generic-master.xml)
n'inclut aucun contenu domain. Ne pas mélanger les deux scopes dans un master
unique pour les filtrer ensuite avec des contextes ou conditions cachés.

Référence : [include et chemins relatifs Liquibase](https://docs.liquibase.com/community/reference-guide-5-0-4/changelog-attributes/include).

## Choisir la nouvelle version selon le déploiement

Examiner l'historique **réel des déploiements**, pas seulement les tags, commits
ou dossiers présents. La convention locale est :

| État de la version de référence | Version des nouvelles modifications |
| --- | --- |
| Pas encore déployée | Ne pas créer une version par commit ou par ticket ; compléter la version en préparation selon les fichiers applicables. |
| Déployée dans un environnement non productif | Incrémenter le mineur, par exemple v1.0 vers v1.1, puis v1.1 vers v1.2. |
| Déployée en production | Incrémenter le majeur et remettre le mineur à zéro, par exemple v1.2 vers v2.0. |

La promotion d'un livrable existant ne renomme **jamais** ses dossiers, fichiers,
id ou author. Ces numéros organisent les prochaines modifications ; ils ne sont
pas recalculés au changement d'environnement. Si les informations de déploiement
ne permettent pas de choisir, déterminer ce qui manque plutôt qu'inventer une
version. En l'absence de premier historique, fixer la convention initiale du
projet sans présumer que les versions des exemples ont réellement été déployées.

## Historique appliqué immuable

**Ne jamais modifier un fichier de migration déjà appliqué dans un environnement**,
y compris développement partagé, intégration, qualification ou production.
Conserver id, author et chemin des changesets : ils participent au suivi de
l'historique. Pour une correction ou un nouveau ticket, ajouter une migration
dans la version appropriée plutôt qu'éditer le fichier ancien.

Une exception précise est autorisée pour les **masters de routage** déjà
déployés : ils peuvent recevoir de **nouveaux include ajoutés à la suite**,
en conservant les références et l'ordre existants. Cette évolution append-only
n'autorise pas la modification des migrations pointées ni la suppression ou
le remplacement d'un include historique.

Ne pas masquer un écart par clearCheckSums, validCheckSum, runOnChange, runAlways,
changelogSync ou une autre manipulation du journal. Un défaut de checksum se
traite en comprenant l'écart et l'historique, sans désactiver la vérification.
Une migration qui n'a été appliquée nulle part peut être retravaillée selon le
périmètre demandé ; privilégier un fichier neuf pour une nouvelle modification
afin de conserver la traçabilité du travail.

Référence : [identité, suivi et checksum des changesets](https://docs.liquibase.com/oss/user-guide-4-33/what-is-a-changeset).

## XML déclaratif et modification cohérente

Privilégier les change types déclaratifs : createTable, addColumn,
addForeignKeyConstraint, createIndex, etc. Le terme initial « NoSQL » désigne ici
**l'absence de SQL brut dans les migrations**, pas l'introduction d'une base NoSQL.
Un bloc sql ou sqlFile n'est utilisé que si aucune opération native compatible
ne couvre le besoin ; documenter en français la raison et la dépendance au SGBD.

Regrouper autant que possible dans un même changeset la création d'une table,
ses colonnes, sa clé primaire et ses clés étrangères. Ne pas fabriquer un
changeset par contrainte pour une seule création logique. Une table de référence
indépendante constitue cependant sa propre modification cohérente et précède
le changeset de la table qui la référence.

Les [exemples de création](../../../.agents/skills/liquibase-migrations/assets/single-tenant/v1.0/create-contact-table.xml)
contiennent la table, sa PK et sa FK ensemble, puis un rollback XML explicite
qui retire le lien avant la table. Chaque changeset d'exemple fournit son propre
rollback ; la nouvelle colonne facultative de v1.1 ne réécrit pas v1.0.

## Transactions et rollback par changeset

runInTransaction=true demande une transaction pour le changeset **lorsque le
SGBD et les opérations le permettent**. Cela ne garantit pas l'atomicité de tout
DDL : certains SGBD auto-valident des opérations. Évaluer les changements et
tester sur le moteur du projet, sans découper artificiellement la création par
défaut ni promettre un résultat universel.

Le bloc rollback définit la logique de retour lorsqu'un rollback est demandé.
Il ne garantit pas son exécution automatique après un échec d'update sur un
moteur qui a déjà auto-validé du DDL. En cas d'échec partiel, diagnostiquer l'état
réel et prévoir une reprise cohérente. Ne pas présenter une succession de
changesets comme une transaction globale du livrable.

Tester le rollback des changesets concernés et l'ordre inverse des dépendances.
Un drop retire des données : le rollback de structure ne constitue pas une
sauvegarde ni une promesse de restauration de leur contenu. Examiner le SQL
généré et utiliser les procédures de retour du projet avant toute base réelle.
Références : [runInTransaction](https://docs.liquibase.com/reference-guide/changelog-attributes/runintransaction)
et [rollback-count](https://docs.liquibase.com/community/reference-guide-5-0/init-update-and-rollback-commands/rollback-count).

## Isolation multi-tenant et intégration

Les modèles utilisent `${tenantSchema}` pour domain et `${genericSchema}` pour
generic. Le projet injecte ces noms selon sa stratégie de schemas/datasources ;
aucun identifiant réel ni secret n'est présent dans les XML. Les schémas sont
provisionnés par le mécanisme du projet avant les migrations d'exemple.

Le suivi DATABASECHANGELOG et son verrou doivent correspondre au périmètre migré.
Avec les mêmes fichiers domain appliqués à plusieurs tenants, partager un seul
journal sans distinction ferait considérer les changesets du tenant suivant
comme déjà exécutés. Vérifier journal/verrou et liquibaseSchemaName, schéma par
défaut ou datasource de chaque exécution ; le generic partagé se suit une fois
dans son propre périmètre. Ne pas improviser des lancements concurrents sur
une production ni demander des secrets pour préparer une migration.

## Vérifier avant intégration

Valider XML et graphe d'include, ordre, unicité des identités et absence de cycle.
Exécuter les migrations sur une base locale ou de test adaptée au moteur cible,
puis vérifier colonnes, PK/FK, retours par changeset, absence de mélange des
périmètres et conservation du suivi à une seconde exécution.
Vérifier aussi qu'une altération d'une migration appliquée est détectée, sans
outil de contournement. Les modèles sont une base à adapter ; ils ne prouvent
pas le comportement transactionnel d'un autre SGBD ni celui d'une base réelle.
