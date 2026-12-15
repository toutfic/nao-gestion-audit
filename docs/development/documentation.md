# Documentation du code et intentions

## Documenter pour permettre une reprise autonome

Documenter en français tout code créé ou modifié, au front comme au back.
Écrire pour une personne qui découvre le projet ou pour une IA qui ouvre
un seul fichier sans historique de conversation. Elle doit pouvoir comprendre
le besoin, la raison du choix et ce qui risquerait de casser en le modifiant.
Conserver les raisons durables de la demande près du code concerné.

Préciser les invariants utiles au changement, par exemple les garanties de
transaction, les droits, la concurrence, la fermeture des ressources, les
dates et fuseaux, la compatibilité, la pagination, les performances, les
langues ou la gestion des erreurs. Décrire les alternatives écartées si
elles aident à comprendre le choix final.

Éviter les commentaires de remplissage, la paraphrase des lignes évidentes,
les notes temporaires et la copie intégrale d'une conversation. Une justification
doit décrire le comportement final et ses limites réelles, sans présenter une
intention non implémentée comme une garantie acquise.

## Placer et maintenir les explications

- **Au-dessus du type ou de la méthode**, décrire sa responsabilité, ce
  qu'il garantit et ce qu'il délègue. Utiliser Javadoc en Java, KDoc en Kotlin
  et JSDoc en TypeScript, selon les conventions du projet.
- **Dans le corps du traitement**, ajouter un commentaire `//` juste avant
  chaque décision dont la raison ne se déduit pas du code. Expliquer la règle,
  la contrainte ou le risque évité au point précis où il intervient. Couvrir
  aussi le chemin nominal, notamment un ordre imposé, un contrôle de droits,
  un retour anticipé, une absence de rechargement ou un choix de transaction.
  Une description générale de la classe et des traces DEBUG ne suffisent pas
  pour retrouver ces raisons.
- **Dans les fichiers associés**, utiliser la syntaxe adaptée, par exemple
  `<!-- … -->` dans un modèle HTML quand une condition d'affichage le mérite.
  Documenter aussi le pourquoi d'une migration ou du scénario d'un test.
  Pour un format sans commentaires comme JSON, utiliser la documentation
  technique associée sans introduire de syntaxe invalide.

Compléter les explications manquantes dans les traitements touchés, y compris
lorsque le code existant est peu commenté. Si la raison historique est
inconnue, décrire la contrainte vérifiable sans inventer de justification.

À chaque modification, relire la documentation existante autour du code touché.
Mettre à jour ou supprimer tout commentaire devenu faux ou obsolète. La même
obligation concerne les fiches de référence, exemples et configurations touchés.

## Référencer les impacts des deux côtés

Lorsqu'une classe dépend du comportement d'une autre, expliquer leur
collaboration **aux deux extrémités**, même si le lien est indirect. Nommer
les classes et méthodes utiles, préciser qui appelle, émet ou consomme quoi,
à quel moment et pourquoi. Indiquer ce que l'autre côté suppose et ce qu'il
faudra vérifier si ce contrat change. Cette règle vaut aussi pour une
propriété, une annotation ou une configuration qui pilote un traitement.

Pour un événement, relier l'émetteur et le listener par le nom de l'événement.
Pour un échange front/back, utiliser le champ, l'opération ou la route commune.
Préférer les références navigables quand elles sont disponibles, par exemple
`{@link FooService#read(Long)}` en Java ou `[FooService.read]` en KDoc.
Une référence textuelle suffit entre modules. Ne jamais ajouter d'import
vers un détail de [`impl`](patterns/jvm-packages.md) pour documenter un lien.
Cibler les dépendances qui expliquent le comportement et éviter les listes
d'imports ou la duplication d'une même explication.

### Exemple de contrat entre le formulaire et le service

Pour la commande `ASSIGN_TEAM`, la position de chaque membre dans
`ActionDto.personIds` détermine son rôle. Le type de la liste ne révèle pas
cette convention. Dans `OperationForm.submit()`, expliquer le risque au
moment de construire la commande.

```typescript
// Pour ASSIGN_TEAM, AssignmentService.act() côté serveur attend le chef en tête
// de ActionDto.personIds. Un tri pourrait changer le chef ou invalider l'équipe.
command.personIds = [this.leader, ...this.auditors];
```

Dans `AssignmentServiceImpl.assignTeam()`, rappeler pourquoi l'ordre reçu
doit être préservé lors du contrôle des rôles.

```java
// OperationForm.submit() envoie le chef en tête de ActionDto.personIds.
// On vérifie l'habilitation de chef pour le premier membre et celle d'auditeur pour les suivants.
String leader = users.getFirst();
```

Sur le champ `ActionDto.personIds`, préciser que cette convention vaut pour
`ASSIGN_TEAM` et renvoyer à `OperationForm.submit()` et au contrat du service.
Si le chef devient un champ distinct, revoir ensemble la construction de la
commande, sa validation et le test qui vérifie l'attribution des rôles.

### Exemple de collaboration entre composants

Pour une mission existante, `OperationForm.submit()` publie la fiche renvoyée
par le serveur. Dans le formulaire, expliquer pourquoi l'événement transporte
la fiche complète. Dans la vue, expliquer pourquoi elle remplace l'état local.

```typescript
// AssignmentView.complete() a besoin des actions encore autorisées après l'opération.
// Un simple indicateur de succès l'obligerait à relire la mission.
this.completed.emit(result);
```

```typescript
// L'événement completed de OperationForm contient la fiche à jour.
// Remplacer tout l'état de la fiche évite de conserver des actions périmées dans les onglets.
this.item.set(result);
```

## Relecture avant de terminer

Relire le changement en partant de chaque côté de la collaboration, sans
consulter la conversation. Un nouvel arrivant peut-il expliquer pourquoi
cette branche existe, retrouver le partenaire et identifier le risque d'une
modification isolée ? Suivre les références jusqu'au code réel, vérifier
les noms et les garanties, puis compléter les explications manquantes.
Si un élément lié est absent ou hors du périmètre autorisé, préciser le
contrat du côté accessible et signaler ce qui reste à vérifier.
