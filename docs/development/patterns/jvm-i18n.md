# Pattern : application multilingue et traduction Java/Kotlin

## Choisir le lieu de traduction

L'application est toujours multilingue. Pour les contenus affichés par un client,
le serveur transmet en priorité un **code stable et ses paramètres** ; le client
choisit le texte dans sa langue active. La traduction côté serveur est réservée
aux contenus sans rendu par le front, comme un courriel ou un document généré.
Le contrat d'erreur HTTP par défaut est code + arguments publics, sans message traduit.
Le client applique les [conventions de traduction du front](frontend.md) et la
[gestion des erreurs front](frontend-errors.md) pour afficher ces codes.

| Contenu | Contrat et responsabilité |
| --- | --- |
| Erreur ou libellé applicatif affiché par le client | Code et paramètres publics ; traduction et repli dans le client. |
| Courriel, document ou autre contenu généré sans traduction cliente | Traduction serveur avec langue explicite du destinataire et repli défini. |
| Diagnostic technique | Logs serveur, sans le recopier dans les paramètres publics. |
| Donnée saisie par un utilisateur, comme un nom | Reste une donnée ; ne pas inventer une clé de catalogue pour remplacer son contenu. |

Les règles sont identiques en Java et Kotlin. Elles n'imposent aucun framework
de traduction client, package frontend ou bibliothèque applicative privée.

## Codes et paramètres du contrat client

Le code identifie une signification, indépendamment de la langue : par exemple
foo.not-found avec l'identifiant public en premier paramètre. Il ne contient
ni phrase traduite, ni nom de classe technique, ni valeur dynamique intégrée.
Préserver les codes existants et la signification, le type et la position de leurs
paramètres ; modifier ce contrat demande de coordonner ses consommateurs.

```json
{"code":"foo.not-found","arguments":[42]}
```

Le front de l'application reçoit `ErrorDto`. Réserver `ErrorApiDto` aux
[contrats d'erreur](jvm-exceptions.md) exposés à des applications tierces
hors de notre maîtrise sur des routes contenant le segment `/exposed/`.
Les deux formes transmettent **code et arguments**, sans champ message par
défaut. Changer Accept-Language ne modifie pas ce code ni ces paramètres.
Le contrôleur et le gestionnaire d'exceptions ne dépendent pas d'un MessageSource
pour préparer cette réponse. Une panne technique renvoie son code générique,
par exemple error.technical ou error.unexpected, et une liste vide.

Les modèles [Java](../../../.agents/skills/jvm-exceptions/assets/ErrorDto.java.template)
et [Kotlin](../../../.agents/skills/jvm-exceptions/assets/ErrorDto.kt.template)
protègent les tableaux d'entrée et les listes exposées par des copies défensives.
Leur dernier adaptateur autorise uniquement null, String, Boolean et les nombres
standards Byte, Short, Integer/Int, Long, BigInteger, BigDecimal, Float et Double
finis. Les types complexes, sous-types numériques personnalisés, collections,
Throwable, entités et valeurs non finies sont remplacés par **null à la même
position**, sans appel à toString ou String.valueOf sur un objet arbitraire.

Cette défense n'autorise pas le producteur à fournir n'importe quel objet.
Choisir à la source les paramètres réellement destinés au client. Une date ou
un identifiant particulier demande une représentation publique explicite, par
exemple une chaîne ISO convenue. Une String peut déjà contenir un secret ou
un diagnostic : le filtre de types ne peut pas l'identifier ni la rendre sûre.
Ne jamais y placer une cause, une requête SQL, des identifiants de connexion ou une entité
sérialisée. Les valeurs autorisées sont immuables ; les copies des conteneurs
évitent qu'un appelant transforme ensuite les paramètres d'une réponse.

Les quatre racines d'exceptions restent celles du
[pattern des exceptions](jvm-exceptions.md). BusinessException et
ApplicationSecurityException conservent leurs codes et paramètres ; elles ne
traduisent rien. Le dernier adaptateur HTTP protège leur sortie. La nouvelle
frontière de traduction ne change ni les transactions, ni les niveaux de logs,
ni leur déduplication, ni les mécanismes Spring Security et ResponseStatus.
Les statuts déjà délégués à Spring conservent leur resolver existant ; ne pas
les réécrire uniquement pour appliquer une nouvelle enveloppe.

## Catalogues et rendu du client

Réutiliser le moteur et les catalogues du client. Les exemples anglais, français
et espagnols fournis avec les
[exceptions](../../../.agents/skills/jvm-exceptions/assets/messages/messages.properties)
et les [services](../../../.agents/skills/jvm-services/assets/messages/messages.properties)
sont désormais des **exemples de catalogues client**. Leur format properties et
leurs paramètres positionnels doivent être adaptés au moteur frontend réellement
utilisé ; ils ne constituent pas une obligation de charger un MessageSource HTTP.

Garder les mêmes codes et paramètres dans les langues prises en charge. Définir
dans le client la langue de repli et le comportement d'un code absent : un texte
public générique, sans diagnostic interne. Traduire les paramètres textuels qui
le nécessitent dans ce même moteur ; ne pas concaténer des morceaux de phrase
déjà traduits dans le serveur. Les langues des exemples ne limitent pas celles
du produit. Vérifier les variantes et règles du moteur choisi, notamment nombres,
dates et pluriels lorsque le contenu l'exige.

## Traduction serveur pour un canal sans front

Ajouter une traduction serveur lorsqu'un canal concret la nécessite, pas pour
rétablir un message humain dans toutes les réponses HTTP. Le contrat public
[UserMessageService Java](../../../.agents/skills/jvm-i18n/assets/UserMessageService.java.template)
ou [Kotlin](../../../.agents/skills/jvm-i18n/assets/UserMessageService.kt.template)
et son impl interne illustrent la résolution d'un objet de courriel :

```java
String subject = userMessageService.resolve(
        "email.subject.welcome", new Object[] {recipientName}, recipientLocale);
```

```kotlin
val subject = userMessageService.resolve(
    "email.subject.welcome", arrayOf(recipientName), recipientLocale,
)
```

La locale appartient au destinataire ou au document concerné. La passer
explicitement depuis sa préférence ou la règle du cas d'usage, y compris pour
un scheduler et une tâche asynchrone. Ne pas la déduire de Locale.getDefault(),
du thread HTTP courant ou de la langue de la JVM. Consigner la langue de repli.

Le modèle réutilise MessageSource avec un catalogue de base anglais et un repli
générique anglais si le code manque partout. Il suppose que le MessageSource
injecté **désactive le repli vers la locale système**. Les ressources optionnelles
[user-messages](../../../.agents/skills/jvm-i18n/assets/messages/user-messages.properties)
illustrent un objet de courriel en trois langues. Si elles sont placées sous
src/main/resources/i18n, un réglage Spring Boot possible est :

```yaml
spring:
  messages:
    basename: i18n/user-messages
    fallback-to-system-locale: false
```

Ce réglage est **optionnel et propre au canal traduit côté serveur**. Sans besoin
de ce canal, ne pas installer son service, ses catalogues ou cette configuration.
Avec un MessageSource personnalisé ou plusieurs catalogues, préserver les beans
existants et qualifier le bon assemblage ; ne pas les écraser pour copier l'exemple.
La présence seule d'un argument Locale ne garantit pas le comportement de repli
d'un MessageSource configuré autrement.

Les paramètres d'un rendu serveur peuvent être des dates ou valeurs contrôlées
adaptées à son moteur. La liste blanche de l'enveloppe HTTP n'y est pas imposée.
Le contenu reste destiné à son destinataire : choisir et formater ses données
en fonction du canal, sans propager des diagnostics techniques.

## Vérifier le comportement

Vérifier en Java et Kotlin que les réponses client gardent code + arguments sans
message, indépendamment de la locale HTTP ; que les paramètres sont copiés et
les objets non publics neutralisés ; et que les pannes techniques gardent une
liste vide. Conserver les tests de statuts, sécurité, logs et transactions déjà
requis par les autres patterns.

Pour un canal réellement traduit côté serveur, vérifier les langues prises en
charge, le repli anglais et un code absent avec une locale JVM différente.
Vérifier que la langue du destinataire est passée explicitement, notamment en
arrière-plan. Le [skill jvm-i18n](../../../.agents/skills/jvm-i18n/SKILL.md) guide
l'intégration sans imposer ces fichiers aux projets qui n'en ont pas besoin.
