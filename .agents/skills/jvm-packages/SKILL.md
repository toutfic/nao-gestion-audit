---
name: jvm-packages
description: >-
  Choisir les packages et domaines d'un développement Java/Kotlin, organiser
  récursivement contrats et impl, placer entités/repositories/configurations,
  ou réduire les dépendances entre domaines sous com.calinfo.nomapplication.
  À utiliser avant de créer ou déplacer un type ou d'ajouter une dépendance.
---

# Domaines et packages Java/Kotlin

Lire le [pattern des packages](../../../docs/development/patterns/jvm-packages.md)
et les [stéréotypes](../../../docs/development/patterns/jvm-stereotypes.md).
Le but est de comprendre une capacité par ses contrats visibles, avec peu de
connaissance des autres packages et sans parcourir ses détails impl.

## Choisir l'emplacement et les dépendances

1. Identifier le langage et la racine com.calinfo.nomapplication existante.
   Les noms des packages sont anglais et en minuscules. Repérer les domaines
   métier et techniques, leurs contrats et leurs dépendances réelles.
2. Choisir un domaine cohérent. La même logique peut se répéter dans tout
   sous-ensemble, y compris hors app et dans les domaines techniques. Ne pas
   créer des packages vides, une couche globale par stéréotype ou un sous-package
   supplémentaire sans gain de compréhension et de cohésion.
3. Placer les contrats utiles hors de impl et les détails dans le périmètre
   impl approprié. Chaque frontière s'applique aussi au parent et aux frères.
   Une classe ne consomme pas le contenu d'un périmètre impl auquel elle est
   extérieure, même si son propre package porte aussi le nom impl.
   Injecter l'interface publique d'un service caché, pas son implémentation.
4. Garder les Entity hors impl et exposer uniquement la lecture dans les
   repositories publics. Les repositories permettant l'écriture restent dans
   impl et sont utilisés par les services internes. Vérifier l'héritage des
   méthodes ; readOnly ou le nom ReadRepository ne retire pas save/delete.
5. Favoriser une config globale lisible. Vérifier les scans Spring sans importer
   les classes cachées depuis une configuration extérieure ; un assemblage qui
   nomme les détails internes reste dans leur propre périmètre impl.
6. Réduire les collaborations inutiles. Le nombre et la direction des liens
   contribuent au choix du découpage, sans seuil magique. Éviter les cycles et
   la connaissance des détails d'autres domaines ; ne pas cacher le couplage
   dans common ou une série d'interfaces sans responsabilité.

## Intégrer les ressources existantes

Les [modèles CRUD Java/Kotlin](../jvm-services/SKILL.md#modèles-java-et-kotlin)
montrent un contrat public, son implémentation interne et les repositories
Read/Write séparés. Leur __PACKAGE__ désigne le domaine public ; adapter les
déclarations et imports, ainsi que les chemins des sources. Réutiliser les
marqueurs et enveloppes communes déjà présents.

Choisir le placement d'un scheduler au cas par cas : dans impl s'il est un
détail interne, hors impl s'il aide à comprendre la fonctionnalité périodique du
package. Le nettoyage des données du domaine et l'appel périodique à un service
externe illustrent ces deux possibilités dans la fiche. Si le scheduler est
caché, son listener direct reste dans le même périmètre impl ; s'il est visible,
le listener peut être ailleurs sans dépendance interdite. Conserver le
[chemin de relance proxifié](../java-scheduler/SKILL.md).
Les configurations de pools s'intègrent dans config. Une classe concrète sans
interface reste possible si elle ne crée pas de dépendance interdite : le
contrat public est nécessaire pour consommer une implémentation cachée.

Adapter la visibilité au langage : Java package-private n'englobe pas les
sous-packages ; Kotlin internal porte sur le module, pas sur le domaine.
Ces modificateurs ne remplacent pas la vérification des dépendances. Garder
les open nécessaires aux proxys selon le [guide Kotlin](../../../docs/development/kotlin-spring.md).

## Relire et vérifier

Documenter le rôle et les collaborations en français. Examiner signatures,
injections, héritage et références qualifiées en plus des imports. Un autre
package doit comprendre et utiliser la capacité sans dépendre de impl ni de
l'ensemble de l'application. Compiler et vérifier les comportements concernés
par un déplacement, notamment scan Spring, proxies, repositories et transactions.
Utiliser les contrôles d'architecture déjà présents sans imposer un outil nouveau.
