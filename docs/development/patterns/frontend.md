# Conventions de développement front

Ces conventions s'appliquent à toute interface cliente. Adapter les entrées, les événements, les services et l'interception des erreurs aux mécanismes du projet. Angular et RxJS sont des exemples de technologies utilisables. La priorité est l'autonomie du composant.

## Organiser le code par domaine

Avant de créer ou déplacer un élément, identifier le domaine métier à partir de
ses responsabilités. Suivre un cas d'usage de l'écran au service d'accès, puis
de la route au contrôleur et au service du back. Faire aussi ce parcours en
sens inverse lorsqu'on part du back. Pour une même fonctionnalité, conserver
**le même nom anglais et le même périmètre métier** des deux côtés.

Par exemple, si les missions et le catalogue constituent deux domaines,
retrouver `assignment` et `catalogue` au même niveau dans le front et dans les
[packages du back](jvm-packages.md#domaines-communs-au-front-et-au-back).
Le catalogue reste dans son domaine même si la fiche d'une mission le consulte.
Le pluriel de l'URL `/api/v1/assignments` est indépendant du nom du domaine.

Un domaine peut contenir des sous-domaines métier ou techniques ayant leur
propre responsabilité. Adapter la structure interne à chaque technologie.
Un composant purement visuel ou un traitement de fond ne justifie aucun
dossier vide de l'autre côté. Si le découpage existant diverge, vérifier
le contrat réel et expliquer les écarts justifiés près du point d'échange.
Signaler les écarts hors périmètre sans renommer le reste de l'application.

Une fonctionnalité consomme ce que les autres domaines exposent par leurs points d'entrée publics. Elle ne va pas chercher un fichier de fonctionnement interne dans un domaine voisin. Une personne qui ouvre le domaine doit comprendre ce qu'elle peut afficher, appeler ou écouter sans parcourir ses détails d'implémentation. Garder les dépendances peu nombreuses et explicites. Utiliser le système de dossiers, modules, imports et exports de la technologie choisie.

Par exemple, `contact` peut exposer son écran et le contrat de lecture d'un contact. Un panneau d'adresse propre à cet écran peut y rester. Si la gestion des adresses sert plusieurs fonctionnalités et constitue un domaine autonome, exposer le panneau et ses commandes depuis `address`. Les domaines techniques partagés, comme la traduction et le traitement des erreurs, se justifient par un usage commun. Créer les répertoires lorsque le besoin apparaît.

### Un dossier par composant

Dans son domaine, donner à chaque composant un dossier qui porte son nom
en anglais, en minuscules avec des tirets. Regrouper son code TypeScript,
son modèle HTML et ses styles CSS ou SCSS pour retrouver tous ses éléments
en ouvrant un seul dossier. Appliquer aussi cette règle aux sous-composants.

Par exemple, le formulaire et la liste des contacts ont chacun leur dossier
dans le domaine `contact`.

```text
contact/
├── contact-form/
│   ├── contact-form.ts
│   ├── contact-form.html
│   └── contact-form.scss
└── contact-list/
    ├── contact-list.ts
    ├── contact-list.html
    └── contact-list.scss
```

Conserver les conventions de fichiers du projet, par exemple le suffixe
`.component` s'il est utilisé. Ne créer que les fichiers utiles au composant.
Éviter les dossiers séparés par extension et les fichiers de plusieurs
composants mélangés à la racine du domaine. Les styles communs restent au
niveau où ils sont réutilisés.

### Services et modèles du domaine

Dans chaque domaine qui appelle le back, réunir dans **`service/`** le service
d'accès et les modèles des requêtes et réponses qu'il échange. On retrouve
ainsi le contrat sans ouvrir les écrans qui l'utilisent. Garder l'état de
saisie ou d'affichage propre à un composant dans son dossier.

```text
assignment/
├── assignment-view/
│   ├── assignment-view.ts
│   ├── assignment-view.html
│   ├── assignment-view.scss
│   └── assignment-view-control.service.ts   (si pilotage externe)
└── service/
    ├── assignment.service.ts
    └── assignment.model.ts
catalogue/
├── catalogue-view/
│   ├── catalogue-view.ts
│   └── catalogue-view.html
└── service/
    ├── catalogue.service.ts
    └── catalogue.model.ts
```

Créer un service de [pilotage externe](frontend-components.md#une-commande-pour-une-instance-ou-pour-toutes)
seulement si un autre composant doit pouvoir commander la vue. Le placer
dans `assignment-view/`, y compris si sa portée couvre toutes les instances
de cette vue. L'état interne et la logique de rafraîchissement restent dans
la vue. Si celle-ci utilise le catalogue, passer par le contrat public de
`catalogue` au lieu de recopier ses modèles dans `assignment/service/`.

## Traduire tout texte destiné à l'utilisateur

Utiliser une clé stable résolue avec la langue de l'utilisateur pour chaque texte que l'application fournit, y compris boutons, titres, espaces réservés, états vides, messages de validation, notifications et libellés d'accessibilité. Ajouter la traduction dans les catalogues des langues prises en charge. Par exemple, un bouton de rafraîchissement utilise `contacts.actions.refresh`. Le mot « Actualiser » appartient au catalogue français.

Les données saisies, comme le nom d'un contact, gardent leur valeur. Pour un texte dynamique, traduire une phrase complète avec des paramètres nommés ou positionnels selon le moteur existant. Pour une erreur portant un code et des arguments publics, appliquer le même mécanisme, selon le [contrat de traduction avec le back](jvm-i18n.md).

## Représenter les appels au back et leurs objets

Tout accès au back passe par un service dédié à une ressource ou à un ensemble cohérent d'opérations. Le composant appelle une méthode du service. Le service connaît le protocole, l'adresse, les paramètres et la forme de la réponse. Le principe vaut aussi pour un back non REST. Un client de transport commun peut être réutilisé à l'intérieur de ces services.

Les routes destinées au front de l'application sont internes, même si elles
sont documentées dans Swagger ou ReDoc. Pour un nouvel écran, reprendre les
types du contrat interne, par exemple `ContactResource`. Le préfixe `/api`
n'implique ni `ContactApiResource` ni une route `/exposed/`. Ces conventions
sont réservées aux [contrats publiés pour des tiers](jvm-rest-api.md).

Dans les [URL de l'application](jvm-rest-api.md), chaque nom de ressource reste au pluriel, même pour une lecture individuelle. Le service d'accès utilise donc `/api/v1/contacts/{id}` pour lire un contact. Respecter le contrat publié par le back et signaler un écart avant de changer une route côté client.

Pour un CRUD sur `/api/v1/contacts`, l'écran peut utiliser le contrat suivant.

| Méthode du service d'accès | Appel représenté |
| --- | --- |
| `list(start, limit)` | `GET /api/v1/contacts` avec les paramètres de pagination |
| `read(id)` | `GET /api/v1/contacts/{id}` |
| `create(input)` | `POST /api/v1/contacts` |
| `update(id, input)` | `PUT /api/v1/contacts/{id}` |
| `delete(id)` | `DELETE /api/v1/contacts/{id}` |

Les objets de requête et de réponse du front sont des **vues du contrat HTTP consommé par l'écran**. Partir du schéma et des données réellement échangées. Garder des noms et types cohérents avec la sérialisation, le sens des identifiants et des relations, les champs facultatifs ou nuls et la structure des collections. Par exemple, conserver un `addressId` nullable si le contact peut ne pas avoir d'adresse. Si la liste retourne `{ data, count }`, préserver le total et les éléments de la page. Un modèle de formulaire ou d'affichage peut ajouter son propre état, comme la ligne sélectionnée, sans l'envoyer dans le corps d'une mise à jour.

## Choisir entre View, Form et List

Choisir le suffixe selon la responsabilité principale. Comparer les composants
équivalents de plusieurs domaines et reprendre le même suffixe pour le même
rôle dans le nom du type, du dossier et des fichiers.

| Suffixe | Responsabilité principale | Exemple |
| --- | --- | --- |
| `View` | Présenter une fiche ou un écran, coordonner ses parties et ses actions. | `AssignmentView` affiche la mission et ouvre un formulaire. |
| `Form` | Recueillir des valeurs, les valider et soumettre la saisie. | `OperationForm` permet de choisir les membres d'une équipe. |
| `List` | Présenter une collection, sa pagination et sa sélection. | `ContactList` permet de parcourir les contacts. |

Une vue peut déclencher des actions. La présence d'un champ de filtre ne
transforme pas une vue ou une liste en formulaire. Un dialogue qui demande
uniquement une confirmation ne justifie pas à lui seul le suffixe `Form`.
Une vue et son formulaire peuvent donc coexister, chacun dans son dossier.

## Garder les écrans comparables cohérents

Avant de développer un écran, examiner un écran du même type. Reprendre sa convention pour les paramètres, les noms d'opérations, le chargement, les événements et les erreurs. Si la fiche contact prend un identifiant et charge ses données, une fiche adresse comparable suit le même principe. Un objet déjà inclus dans la réponse du back ou une prévisualisation de modifications non enregistrées peuvent justifier un autre contrat. Documenter la raison près de ce contrat.

## Concevoir les composants et les chemins d'erreur

- Pour tout composant, définir ce qu'il reçoit, ce qu'il charge lui-même, les commandes qu'un tiers peut lui adresser et les événements qu'il émet. La [fiche sur les composants autonomes](frontend-components.md) détaille le pilotage d'une instance ou de toutes les instances du même type, avec un schéma de panneau d'adresse.
- Pour tout appel qui peut échouer, appliquer le [traitement des erreurs front](frontend-errors.md). L'interception est centrale par défaut. L'appelant peut prendre la main pour une alternative ou déléguer explicitement au traitement commun. Un même échec doit produire au plus une notification à l'utilisateur.
