# Composants front autonomes et pilotage externe

Un composant doit pouvoir fonctionner dès qu'il reçoit ses entrées publiques. Il obtient les données complémentaires via les services d'accès au back, gère son affichage et publie les événements utiles à ses consommateurs. Le parent peut ainsi imbriquer deux composants sans connaître leurs objets internes. Ces règles s'appliquent aux propriétés, événements, abonnements ou mécanismes équivalents du framework choisi.

Choisir le [nom selon le rôle](frontend.md#choisir-entre-view-form-et-list)
et conserver [un dossier par composant](frontend.md#un-dossier-par-composant).
Un panneau réutilisé à plusieurs endroits garde un seul dossier de sources,
quel que soit le nombre d'instances affichées. Les éventuels services de
pilotage résident avec ce panneau. Les services d'accès au back et leurs
modèles résident dans [`service/` du domaine](frontend.md#services-et-modèles-du-domaine).

## Exemple d'imbrication

Une fiche contact contient un panneau d'adresse. Si le back rattache l'adresse au contact, le `contactId` peut suffire en entrée du panneau. Lors du chargement ou d'un rafraîchissement, le panneau lit le contact via le service dédié, récupère `contact.addressId` et, si la relation existe, lit l'adresse via le service qui expose l'opération correspondante. Si le contact n'a aucune adresse, le panneau affiche l'état vide traduit. Adapter ces entrées au contrat réel du back. Un objet déjà fourni peut suffire si c'est la convention des écrans équivalents.

## Une commande pour une instance ou pour toutes

Réserver les services de pilotage aux **commandes dont un composant extérieur a besoin**, telles que `refresh()`. Le panneau garde ses opérations et son état internes. Par exemple, lui seul décide de relire le contact, d'en extraire l'adresse et d'afficher l'état vide si elle manque. Le service de pilotage transmet la demande de rafraîchissement. Les services d'accès au back encapsulent les échanges avec le serveur. L'appelant obtient le service de pilotage par un contrat public, sans conserver de référence au composant graphique.

Lorsque plusieurs exemplaires sont affichés, privilégier **deux services**. Les noms suivants illustrent leurs portées.

| Service public | Comment l'utiliser |
| --- | --- |
| `AddressPanelControl`, lié à une instance | À sa création, le panneau peut fournir son service d'instance à son hôte via une sortie publique. Une barre d'actions à laquelle l'hôte transmet ce service appelle `refresh()` sur le panneau voulu. Si le framework fournit déjà une portée par instance, elle peut servir à obtenir le même contrat. |
| `AddressPanelsControl`, commun aux panneaux d'adresse | Une barre d'actions globale obtient ce service et appelle `refreshAll()`. La commande atteint une fois chacun des panneaux d'adresse actuellement montés dans le périmètre de l'application, y compris si deux affichent le même contact. |

```mermaid
flowchart LR
    F["Fiche contact"] -->|"contactId"| A["Panneau A"]
    F -->|"même contactId"| B["Panneau B"]
    T["Barre d’actions du panneau A"] -->|"refresh()"| SA["Service de l’instance A"]
    SA --> A
    G["Barre d’actions globale"] -->|"refreshAll()"| SG["Service de tous les panneaux d’adresse"]
    SG --> A
    SG --> B
    A --> D["Services d’accès au back"]
    B --> D
```

Un service unique avec une cible explicite reste possible si cette forme est justifiée dans le projet. Utiliser alors un identifiant d'instance qui distingue A de B même lorsqu'ils partagent le même `contactId`. Quel que soit le mécanisme, libérer abonnements et références au démontage. Une commande passée ne se rejoue pas sur un panneau monté ultérieurement.

## Événements et droit de veto

Le composant publie les événements qui intéressent l'extérieur. Pour une action annulable telle qu'une confirmation, privilégier la paire `beforeConfirm` / `afterConfirm`.

1. Le composant présente `beforeConfirm` successivement aux abonnés dans un ordre défini. Si leur réponse peut être asynchrone, attendre la décision de chacun avant de solliciter le suivant.
2. Au premier veto, interrompre la propagation aux abonnés suivants et annuler l'action. Aucun `afterConfirm` n'est alors émis. Choisir un mécanisme d'écoute qui permet réellement cet arrêt.
3. Si tous laissent passer l'action, le composant l'exécute. Émettre `afterConfirm` une fois la confirmation réussie. En cas d'échec, appliquer la [gestion des erreurs front](frontend-errors.md).
