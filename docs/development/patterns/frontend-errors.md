# Gestion des erreurs du front

Placer le traitement commun des erreurs d’accès au back dans l’intercepteur du
client de transport, ou dans son équivalent pour la pile utilisée. Lui faire
appeler un gestionnaire central également accessible aux appelants. Un échec
de rendu ou de tâche asynchrone hors transport ne traverse pas l’intercepteur.
Raccorder les erreurs non prises en charge de ces parcours au même gestionnaire
via les points de gestion d’erreur du framework ou de l’application.

## Choisir le traitement pour chaque appel

| Intention de l’appelant | Parcours en cas d’échec |
| --- | --- |
| Comportement ordinaire | L’intercepteur délègue au gestionnaire central. L’appelant reçoit un échec et n’exécute pas la suite prévue en cas de succès. |
| Alternative locale suffisante | L’appelant annonce la prise en charge locale avant l’envoi. L’intercepteur lui transmet l’échec. L’appelant applique son alternative et l’intercepteur n’affiche rien. |
| Action locale puis traitement commun | L’appelant annonce le même mode local, effectue son action, puis transmet explicitement l’erreur au gestionnaire central une seule fois. |

Par exemple, un écran peut compter les tentatives de sauvegarde en échec puis
déléguer l’erreur reçue pour afficher le message habituel. Cette délégation
appelle la même fonction que l’intercepteur, sans rejouer la sauvegarde.
Prévoir aussi la délégation des erreurs que l’alternative locale ne couvre pas.

Porter le choix sur **l’appel concerné**, par exemple dans ses options ou son
contexte. Deux requêtes simultanées peuvent avoir des politiques différentes.
Un `catch` placé après l’appel ne peut pas annuler une notification déjà affichée.
Réserver les captures locales aux cas où l’appelant a une action à effectuer.
La journalisation seule relève du gestionnaire central. Si une erreur déjà
traitée continue de remonter, préserver cette information pour qu’une autre
frontière ne répète pas la notification ou le diagnostic.

## Présenter l’erreur à l’utilisateur

Conserver le type d’erreur lorsque le back le publie. Le gestionnaire peut
spécialiser sa réponse selon ce type, un code métier connu ou le statut HTTP
disponible. Respecter le contrat réellement exposé. Par exemple, si le back
transmet `code` et `arguments`, traduire la clé dans la langue de l’utilisateur
avec ses paramètres publics. Une coupure réseau sans réponse, un format
inattendu ou un code inconnu suit le traitement de repli avec un message
traduit. Garder les diagnostics techniques hors des messages utilisateur.
Voir les [conventions front](frontend.md) et le
[contrat d’internationalisation du back JVM](jvm-i18n.md).
