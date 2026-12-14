---
name: liquibase-migrations
description: >-
  Créer ou modifier une migration Liquibase XML, son changeset et rollback,
  structurer les masters et versions d'un projet Java/Kotlin mono ou multi-tenant,
  ou traiter un historique et un checksum sans modifier les migrations appliquées.
---

# Migrations Liquibase

Lire le [pattern commun](../../../docs/development/patterns/liquibase-migrations.md).
Les règles et les ressources XML sont les mêmes dans un projet Java ou Kotlin.

## Préparer le changement

1. Examiner le mécanisme Liquibase existant, sa version, les masters et les
   migrations déjà appliquées dans chaque environnement. Choisir la version à
   partir des déploiements réels : mineur après non-production, majeur après
   production ; ne pas renommer l'historique lors d'une promotion.
2. Choisir le périmètre : domain pour chaque tenant, generic pour les éléments
   partagés ; sans multi-tenant, conserver la structure simple. Examiner les
   journaux/verrous et les datasources/schémas réellement employés.
3. Ajouter un fichier au nom anglais parlant. Seul son master local connaît son
   contenu ; les parents incluent des masters, dans un ordre explicite avec
   relativeToChangelogFile=true. Ne pas inclure une migration profonde depuis
   la racine ni créer de cycles. En multi-tenant, garder les deux parcours séparés.
4. Ne jamais modifier une migration appliquée dans un environnement quelconque,
   ni masquer son checksum. Un master déployé peut seulement recevoir de nouveaux
   include en fin de liste, en conservant ordre et références historiques.
5. Utiliser les change types déclaratifs XML ; SQL brut seulement si aucun type
   natif compatible ne suffit, avec raison documentée en français. Regrouper la
   modification cohérente : table, colonnes, PK et FK ensemble autant que possible.
6. Définir et vérifier le rollback du changeset, avec les dépendances inverses.
   Ne pas promettre un rollback global du livrable ni une atomicité DDL universelle
   sur le seul runInTransaction=true. Ne pas altérer le périmètre clarifié.

## Modèles complets

- [Mono-tenant](assets/single-tenant/changelog-master.xml) : la racine inclut
  v1.0/changelog-master.xml, puis v1.1/changelog-master.xml ; les fichiers de
  création de référence/table et d'ajout de colonne sont inclus localement.
- Multi-tenant : [racine domain](assets/multi-tenant/changelog-domain-master.xml)
  et [racine generic](assets/multi-tenant/changelog-generic-master.xml). Chaque
  version fournit ses deux relais par périmètre, puis chaque domain/generic son
  changelog-master.xml. Aucun master mixte ni filtre implicite n'isole les tenants.

Les versions v1.0/v1.1 illustrent la structure et ne choisissent pas la version
réelle du projet. Adapter les auteurs avant première application, les noms et
types au domaine et au moteur. Les paramètres tenantSchema/genericSchema viennent
de la configuration du projet ; ne pas inscrire de valeurs réelles ou de secrets.
Réutiliser les dossiers et l'historique au lieu de recopier des changesets déjà
appliqués sous une nouvelle identité.

## Vérifier

Documenter en français l'intention, les contraintes, le SQL natif éventuel et la
limite du retour arrière près du changeset. Valider le graphe et le XML puis
exécuter sur une base de test : ordre, tables/PK/FK, rollback par changeset,
second passage sans doublon et séparation des périmètres. Vérifier la détection
des changements de fichiers appliqués, sans clearCheckSums/validCheckSum ou
équivalent. Le test local n'autorise aucun déploiement réel ni modification
d'une base externe.
