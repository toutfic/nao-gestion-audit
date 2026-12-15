---
name: frontend-development
description: >-
  Développer ou revoir un écran, un composant ou un service front, en Angular/RxJS
  ou avec un autre framework. Aligner les domaines avec le back, organiser les
  composants View, Form et List, leurs modèles et services, traduire les libellés,
  traiter une erreur côté client ou piloter plusieurs instances d'un composant.
---

# Développement front

Lire les [conventions front](../../../docs/development/patterns/frontend.md).
Retrouver le domaine métier depuis l'écran et le contrat du back. Comparer
leurs noms et périmètres, même pour une intervention limitée au front.

- Comparer les composants de même rôle avant de [choisir entre View, Form et List](../../../docs/development/patterns/frontend.md#choisir-entre-view-form-et-list). Garder le même suffixe à responsabilité égale.
- Réunir TypeScript, HTML et CSS ou SCSS dans [un dossier par composant](../../../docs/development/patterns/frontend.md#un-dossier-par-composant). Garder les éventuels services de pilotage externe avec le composant. Après un déplacement, vérifier imports, exports, routes, chemins des vues et styles.
- Pour une interface, utiliser le catalogue de traduction du projet et déterminer le minimum de données à transmettre. Consulter la [fiche composants](../../../docs/development/patterns/frontend-components.md) pour les entrées/sorties, le chargement autonome, la portée des commandes et les événements annulables.
- Pour un échange avec le back, regrouper le service d'accès et ses modèles de requête et réponse dans [`service/` du domaine](../../../docs/development/patterns/frontend.md#services-et-modèles-du-domaine). Vérifier leur conformité au contrat réel.
- Pour un écran de l'application, suivre la route interne réelle. La documentation de l'API du front ne justifie ni de créer un contrat tiers ni d'ajouter `exposed` ou le marqueur `Api` aux types du back.
- Pour un échec réseau, applicatif ou asynchrone, lire la [fiche erreurs](../../../docs/development/patterns/frontend-errors.md). Identifier qui prend en charge l'échec et qui affiche le résultat à l'utilisateur.

Appliquer la [documentation du code](../../../docs/development/documentation.md).
En JSDoc, expliquer les responsabilités. Dans les traitements, ajouter des
commentaires `//` en français sur les choix non évidents. Relire chaque lien
important depuis les deux côtés, par exemple l'événement d'un formulaire et
la méthode de la vue qui réagit au résultat.

Vérifier les comportements touchés. Pour une commande ciblée, utiliser deux instances affichées et observer laquelle réagit. Pour une commande globale, vérifier que chacune réagit une fois. Pour un veto, observer l'action et les auditeurs suivants. Pour une erreur déléguée après traitement local, vérifier le nombre de notifications. Pour un nouveau texte, changer la langue et vérifier aussi son nom accessible lorsqu'il existe.
