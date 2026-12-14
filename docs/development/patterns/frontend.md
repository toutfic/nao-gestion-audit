# Conventions de développement front

Ces conventions s'appliquent à toute interface cliente. Adapter les entrées, les événements, les services et l'interception des erreurs aux mécanismes du projet. Angular et RxJS sont des exemples de technologies utilisables. La priorité est l'autonomie du composant.

## Organiser le code par domaine

Regrouper ce qui évolue ensemble dans un domaine nommé en anglais, par exemple `contacts`, `billing` ou `security`. Un domaine peut contenir des sous-domaines métier ou techniques quand ils ont une responsabilité propre. Le [découpage du back par domaine](jvm-packages.md) donne le principe. Côté front, les unités à ranger sont notamment les écrans, composants, contrats d'entrée/sortie, services d'accès aux données et commandes publiques de pilotage.

Une fonctionnalité consomme ce que les autres domaines exposent par leurs points d'entrée publics. Elle ne va pas chercher un fichier de fonctionnement interne dans un domaine voisin. Une personne qui ouvre le domaine doit comprendre ce qu'elle peut afficher, appeler ou écouter sans parcourir ses détails d'implémentation. Garder les dépendances peu nombreuses et explicites. Utiliser le système de dossiers, modules, imports et exports de la technologie choisie.

Par exemple, `contacts` peut exposer son écran et le contrat de lecture d'un contact. Un panneau d'adresse propre à cet écran peut y rester. Si la gestion des adresses sert plusieurs fonctionnalités et constitue un domaine autonome, exposer le panneau et ses commandes depuis `addresses`. Les domaines techniques partagés, comme la traduction et le traitement des erreurs, se justifient par un usage commun. Créer les répertoires lorsque le besoin apparaît.

## Traduire tout texte destiné à l'utilisateur

Utiliser une clé stable résolue avec la langue de l'utilisateur pour chaque texte que l'application fournit, y compris boutons, titres, espaces réservés, états vides, messages de validation, notifications et libellés d'accessibilité. Ajouter la traduction dans les catalogues des langues prises en charge. Par exemple, un bouton de rafraîchissement utilise `contacts.actions.refresh`. Le mot « Actualiser » appartient au catalogue français.

Les données saisies, comme le nom d'un contact, gardent leur valeur. Pour un texte dynamique, traduire une phrase complète avec des paramètres nommés ou positionnels selon le moteur existant. Pour une erreur portant un code et des arguments publics, appliquer le même mécanisme, selon le [contrat de traduction avec le back](jvm-i18n.md).

## Représenter les appels au back et leurs objets

Tout accès au back passe par un service dédié à une ressource ou à un ensemble cohérent d'opérations. Le composant appelle une méthode du service. Le service connaît le protocole, l'adresse, les paramètres et la forme de la réponse. Le principe vaut aussi pour un back non REST. Un client de transport commun peut être réutilisé à l'intérieur de ces services.

Pour un back qui propose un CRUD sur `/api/v1/contacts`, voici le contrat que pourrait utiliser l'écran. Garder les noms et les opérations effectivement proposés par le projet.

| Méthode du service d'accès | Appel représenté |
| --- | --- |
| `list(start, limit)` | `GET /api/v1/contacts` avec les paramètres de pagination |
| `read(id)` | `GET /api/v1/contacts/{id}` |
| `create(input)` | `POST /api/v1/contacts` |
| `update(id, input)` | `PUT /api/v1/contacts/{id}` |
| `delete(id)` | `DELETE /api/v1/contacts/{id}` |

Les objets de requête et de réponse du front sont des **vues du contrat public du back**. Partir du schéma de l'API ou du contrat réellement exposé. Garder des noms et types cohérents avec la sérialisation, le sens des identifiants et des relations, les champs facultatifs ou nuls et la structure des collections. Par exemple, conserver un `addressId` nullable si le contact peut ne pas avoir d'adresse. Si la liste retourne `{ data, count }`, préserver le total et les éléments de la page. Un modèle de formulaire ou d'affichage peut ajouter son propre état, comme la ligne sélectionnée, sans l'envoyer dans le corps d'une mise à jour.

## Garder les écrans comparables cohérents

Avant de développer un écran, examiner un écran du même type. Reprendre sa convention pour les paramètres, les noms d'opérations, le chargement, les événements et les erreurs. Si la fiche contact prend un identifiant et charge ses données, une fiche adresse comparable suit le même principe. Un objet déjà inclus dans la réponse du back ou une prévisualisation de modifications non enregistrées peuvent justifier un autre contrat. Documenter la raison près de ce contrat.

## Concevoir les composants et les chemins d'erreur

- Pour tout composant, définir ce qu'il reçoit, ce qu'il charge lui-même, les commandes qu'un tiers peut lui adresser et les événements qu'il émet. La [fiche sur les composants autonomes](frontend-components.md) détaille le pilotage d'une instance ou de toutes les instances du même type, avec un schéma de panneau d'adresse.
- Pour tout appel qui peut échouer, appliquer le [traitement des erreurs front](frontend-errors.md). L'interception est centrale par défaut. L'appelant peut prendre la main pour une alternative ou déléguer explicitement au traitement commun. Un même échec doit produire au plus une notification à l'utilisateur.
