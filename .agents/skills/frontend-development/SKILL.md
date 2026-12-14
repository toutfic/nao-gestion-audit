---
name: frontend-development
description: >-
  Développer ou revoir un écran, un composant ou un service front, en Angular/RxJS
  ou avec un autre framework. Utiliser aussi pour traduire des libellés, représenter
  un contrat du back, traiter une erreur côté client ou piloter plusieurs instances
  d'un composant.
---

# Développement front

Lire les [conventions front](../../../docs/development/patterns/frontend.md). Repérer un écran comparable, le domaine concerné et les points d'entrée publics avant de choisir les fichiers à modifier.

- Pour une interface, utiliser le catalogue de traduction du projet et déterminer le minimum de données à transmettre. Consulter la [fiche composants](../../../docs/development/patterns/frontend-components.md) pour les entrées/sorties, le chargement autonome, la portée des commandes et les événements annulables.
- Pour un échange avec le back, vérifier le contrat réel puis adapter le service et les objets de requête/réponse à ce contrat. Distinguer ce service d'accès des services qui permettent de commander un composant depuis l'extérieur.
- Pour un échec réseau, applicatif ou asynchrone, lire la [fiche erreurs](../../../docs/development/patterns/frontend-errors.md). Identifier qui prend en charge l'échec et qui affiche le résultat à l'utilisateur.

Vérifier les comportements touchés. Pour une commande ciblée, utiliser deux instances affichées et observer laquelle réagit. Pour une commande globale, vérifier que chacune réagit une fois. Pour un veto, observer l'action et les auditeurs suivants. Pour une erreur déléguée après traitement local, vérifier le nombre de notifications. Pour un nouveau texte, changer la langue et vérifier aussi son nom accessible lorsqu'il existe.
