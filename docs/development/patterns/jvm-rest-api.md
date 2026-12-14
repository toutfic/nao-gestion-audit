# Pattern : URL, contrats HTTP et listes Java/Kotlin

## Nommage et version des URL

Ce pattern complète les [contrôleurs et services](jvm-services.md) et les
[stéréotypes](jvm-stereotypes.md). Il définit les routes, les verbes, les statuts,
les composantes et les listes, en Java comme en Kotlin. Les principes des deux
captures fournies sont consignés ici ; leurs fichiers temporaires ne sont pas
nécessaires dans un projet qui reprend ce template.

Les chemins et noms de paramètres définis par l'application sont en
**minuscules**, en anglais, avec des **tirets entre les mots**. Employer des noms
de ressources au pluriel pour les collections, par exemple alerts-credit.
Ne pas placer de nom de classe, espace, underscore ou camelCase dans le chemin.
Cette convention concerne les éléments du contrat : elle ne demande pas de
modifier la casse des identifiants opaques, valeurs de filtres ou données fournis
par les clients. Les noms des classes Java/Kotlin restent en PascalCase.

**Toute nouvelle URL d'API est versionnée.** Choisir une convention homogène
dans le projet :

| Variante | Exemple | Choix |
| --- | --- | --- |
| Version dans le chemin | /api/v1/alerts-credit | Recommandée pour un nouveau contrat. |
| Version en paramètre | /api/alerts-credit?version=1 | Alternative si c'est la convention du projet. |

Dans la seconde variante, le routage doit réellement sélectionner la version,
par exemple par une condition Spring `params = "version=1"`. Ne pas seulement
accepter un paramètre ignoré et appeler cela du versionnement. Les liens
produits, dont Location, conservent la version choisie. Ne pas maintenir deux
variantes simultanées sans besoin de compatibilité.

Le nom de ressource de l'exemple est **AlertCreditResource**. À une frontière
documentée par Swagger/OpenAPI ou Redoc, appliquer la convention existante :
AlertCreditApiResource et AlertCreditApiController. La forme du chemin ne change
pas et Api ne se propage pas au moteur. Le segment private éventuellement déjà
employé se place de façon cohérente, par exemple /api/v1/private/foos ; il
n'installe pas à lui seul une règle de sécurité.

Les exemples Contact/Adresse ci-dessous comportent tous /api/v1, y compris ceux
qui étaient abrégés en /api dans la demande. Préserver les contrats déjà publiés
et les intégrations existantes ; leur alignement nécessite une évolution
explicite et compatible, pas un renommage automatique de toutes les routes.

## Verbes et codes de retour

Pour le CRUD, garder les mêmes noms d'opérations entre contrôleur et service :

| Verbe HTTP | Opération applicative | Intention | Analogie SQL de la capture |
| --- | --- | --- | --- |
| GET | read / list | Lire un objet ou une liste, sans effet de bord métier. | SELECT |
| POST | create | Créer un nouvel objet dans la collection. | INSERT |
| PUT | update | Mettre à jour l'objet désigné conformément au contrat. | UPDATE |
| DELETE | delete | Supprimer l'objet désigné. | DELETE |

L'analogie SQL est pédagogique : elle ne prescrit ni SQL, ni une requête unique,
ni l'accès au repository depuis le contrôleur. Les règles métier restent dans
le service. PUT conserve la même intention lorsqu'il est répété ; ne pas lui
faire exécuter une action cumulative cachée. Ne pas ajouter un autre verbe CRUD
ou une route /create, /read, /update ou /delete pour contourner ces conventions.

| Code | Usage dans le projet |
| --- | --- |
| 200 OK | Lecture, liste paginée ou mise à jour avec représentation. |
| 201 Created | Création réussie ; le modèle renvoie l'objet créé et Location. |
| 204 No Content | Suppression réussie, sans corps ; aussi possible pour une mise à jour sans représentation. |
| 206 Partial Content | Réponse à une requête Range, avec les métadonnées correspondantes. |
| 304 Not Modified | GET/HEAD conditionnel : représentation en cache valide, sans corps. |
| 400 Bad Request | Entrée invalide, y compris paramètres de pagination incorrects. |
| 401 Unauthorized | Authentification absente/invalide ; challenge WWW-Authenticate adapté. |
| 403 Forbidden | Requête comprise mais accès refusé. |
| 404 Not Found | Objet absent ou appartenance au parent non trouvée. |
| 500 Internal Server Error | Incident serveur inattendu empêchant le traitement. |

**Deux précisions corrigent la seconde capture.** Une pagination start/limit
ordinaire répond en 200, pas en 206. Un incident inattendu peut légitimement
produire 500 : le traiter via la gestion d'erreurs commune, sans exposer les
détails internes ni le transformer artificiellement en succès ou erreur client.
Référence : [sémantique des statuts HTTP, RFC 9110](https://www.rfc-editor.org/rfc/rfc9110.html#section-15).

Un en-tête Location de création désigne l'identifiant réellement retourné par
le service après persistance. Sa construction relève de l'adaptation HTTP ;
elle n'introduit pas de métier dans le contrôleur. Le modèle CRUD utilise
ResponseEntity.created(location).body(resource). Les conventions de proxy et
d'URL publique de l'application doivent produire un lien correct pour le client.

La gestion de sécurité existante produit les 401/403 ; ne pas la recopier dans
les méthodes CRUD. Les ExceptionHandler traduisent les erreurs connues sans
intercepter indistinctement toute exception comme une erreur de validation.
Suivre le [pattern des exceptions](jvm-exceptions.md) pour les bases RuntimeException,
codes traduisibles et logs. Le modèle ErrorApiDto expose code et arguments publics, pour traduction cliente,
sans Throwable ni détail technique ; un handler de domaine peut préciser un
statut avant le fallback global, sans catch dans le contrôleur.
Les statuts du tableau ne sont pas un catalogue exhaustif qui obligerait à
remplacer un code plus précis déjà nécessaire au contrat.

## Composante du contact : accès toujours par le parent

Si l'adresse n'a pas de cycle de vie propre dans ce SI et disparaît avec le
contact, elle est une **composante**. Sa représentation de transfert est
AddressDto, ou AddressApiDto à la frontière documentée. Elle ne devient pas
Resource du seul fait qu'une route permet de la désigner.

| Opération | Route |
| --- | --- |
| Liste des adresses d'un contact | GET /api/v1/contacts/{contact-id}/addresses |
| Création d'une composante | POST /api/v1/contacts/{contact-id}/addresses |
| Lecture, mise à jour, suppression d'une composante | GET, PUT, DELETE /api/v1/contacts/{contact-id}/addresses/{address-id} |

**Chaque accès passe par contact-id**, quel que soit le verbe. Utiliser des
noms distincts pour les deux paramètres. Java et Kotlin lient par exemple
`@PathVariable("contact-id")` à la variable contactId et
`@PathVariable("address-id")` à addressId. Un repère local address-id sert à
retrouver la composante au sein du contact ; il n'impose ni identité autonome
ni ajout d'un marqueur Resource artificiel.

Le service vérifie l'existence du contact, les droits applicables et
l'appartenance de l'adresse à ce contact avant de lire ou modifier les données.
Ne pas rechercher uniquement l'adresse par son id en ignorant celui du parent.
Une collection existante sans adresse répond avec une liste paginée vide ;
l'absence du parent suit le contrat 404 du projet. Le contrôleur transmet les
identifiants et les objets typés au service, hors transaction.

## Adresse autonome : ses propres routes de cycle de vie

Si l'adresse peut exister indépendamment d'un contact et possède son cycle de
vie métier, elle est une **Resource** : AddressResource, ou AddressApiResource
dans une API documentée. Son accès principal permet sa gestion autonome :

| Opération | Route |
| --- | --- |
| Liste et création | GET et POST /api/v1/addresses |
| Lecture, mise à jour, suppression | GET, PUT, DELETE /api/v1/addresses/{address-id} |

L'association au contact peut être facultative selon le modèle. Une propriété
contact dans la représentation d'adresse, ou une propriété address dans celle
du contact, peut donc être nullable ; ce ne sont pas des champs à imposer à
tous les domaines. Employer les cardinalités réelles et des références typées
qui évitent une sérialisation récursive contact → adresse → contact.
La suppression d'un contact ne doit pas détruire implicitement l'adresse
autonome sans règle métier explicite. Le choix de cycle de vie est décrit dans
le [cas Personne/Adresse](jvm-stereotypes.md#identifier-une-ressource--cycle-de-vie-métier-et-contexte).

## Relation plusieurs-à-plusieurs : listes filtrées

Si plusieurs contacts partagent plusieurs adresses autonomes, réutiliser les
opérations list des adresses ou des contacts avec le filtre approprié :

- /api/v1/addresses?contact-id=12&start=0&limit=50
- /api/v1/contacts?address-id=34&start=0&limit=50

Les filtres sont reçus comme paramètres typés, puis transmis au service. Celui-ci
applique la relation, les droits et le tenant éventuel dans la requête ; ne pas
charger toute la liste pour filtrer après coup. Un résultat doit contenir chaque
ressource une fois, même si la jointure crée des doublons. Le comptage applique
les mêmes conditions et la même déduplication.

## Listes toujours paginées

**Toute opération applicative list de contrôleur ou de service retourne une
enveloppe DynamicListDto**, même pour un petit volume, une sous-composante ou
une liste filtrée. Ne pas exposer directement List, un tableau, Page ou Slice.
Les types internes du repository peuvent rester ceux de la bibliothèque ; le
service adapte leur résultat au contrat commun.

| Propriété | Sens |
| --- | --- |
| data : List de R | Éléments du lot demandé, jamais null ; liste vide si aucun résultat dans ce lot. |
| count : long / Long Kotlin | Nombre total d'éléments correspondant aux filtres et au périmètre autorisé, avant pagination. |

Le nom **DynamicListDto** est conservé tel que demandé pour cette enveloppe
générique commune aux services et contrôleurs. Cette convention explicite ne
renomme pas l'enveloppe en DynamicListApiDto ; les objets métier qu'elle contient
gardent leur stéréotype Resource/Dto et leur éventuel marqueur Api.

Les modèles [Java](../../../.agents/skills/jvm-services/assets/DynamicListDto.java.template)
et [Kotlin](../../../.agents/skills/jvm-services/assets/DynamicListDto.kt.template)
réalisent le contrat `R extends Serializable` / `R : Serializable` et le marqueur
Dto. Java utilise Getter/Setter Lombok sans Data ; Kotlin ses propriétés natives.
Exemples de signatures, à adapter à la frontière documentée :

```java
/** Liste les contacts autorisés ; start est un décalage et count précède la pagination. */
public DynamicListDto<ContactResource> list(int start, int limit) {
    // Dans le contrôleur : délégation ; filtres et pagination sont traités par le service.
    return contactService.list(start, limit);
}
```

```kotlin
/** Liste les contacts autorisés avec le même contrat de décalage et de comptage. */
fun list(start: Int, limit: Int): DynamicListDto<ContactResource> =
    contactService.list(start, limit)
```

Les paramètres supplémentaires sont des filtres typés selon le besoin réel.
Le contrôleur les lie avec RequestParam et délègue ; le service valide leur sens.
Pour une composante adresse, R peut être AddressDto : le générique Serializable
ne force pas les éléments à devenir Resource.

### Contrat de pagination

- start est le décalage de départ **à partir de zéro**, pas un numéro de page.
  Il doit être positif ou nul. limit est strictement positif et borné.
- Le modèle utilise start=0, limit=50 et un maximum de 200 ; ces valeurs
  illustratives sont à régler selon les capacités et conventions du projet.
  Une valeur hors bornes est rejetée en 400, pas convertie en liste illimitée.
- Appliquer la limite au stockage et un tri déterministe avec clé unique de
  départage, par exemple id ASC. Ne pas tout charger puis découper en mémoire.
- start=3 et limit=2 demandent exactement les éléments aux positions 3 et 4.
  Ne pas arrondir start/limit pour fabriquer PageRequest : cela change le lot.
  L'[adaptateur Java](../../../.agents/skills/jvm-services/assets/OffsetPageable.java.template)
  et son [équivalent Kotlin](../../../.agents/skills/jvm-services/assets/OffsetPageable.kt.template)
  conservent le décalage exact pour l'exemple Spring Data JPA.
- count est le total filtré et autorisé, pas data.size, le nombre de pages ou
  le total de toute la base. Si start dépasse les résultats, data=[] et count
  reste ce total. Sans aucun résultat correspondant, data=[] et count=0.

Le tri stable ne fige pas un jeu de données modifié entre deux appels. Une
transaction readOnly ne garantit pas à elle seule une photographie atomique
entre la requête des données et le comptage ; si le domaine le nécessite,
choisir et vérifier une isolation adaptée. Documenter les limites réelles.
Référence : [PageRequest attend un numéro de page, pas un offset](https://docs.spring.io/spring-data/commons/docs/current/api/org/springframework/data/domain/PageRequest.html).

## Vérification

Vérifier version, minuscules, tirets, verbes et cohérence des routes comparables.
Tester les statuts et les corps réellement rendus, la création 201/Location,
les listes vides, les bornes, un start non aligné et le comptage filtré.
Pour une composante, vérifier qu'un identifiant d'un autre parent n'est pas
accessible via le parent demandé. Les règles restent dans le service, les
contrôleurs sont toujours des passe-plats sans transaction ni repository.
