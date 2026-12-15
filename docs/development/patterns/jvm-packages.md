# Pattern : domaines et packages Java/Kotlin

## But du découpage

Organiser l'application par domaines afin de comprendre les responsabilités,
fonctionnalités et données proposées par un package en lisant ses contrats
visibles. Sa compréhension doit demander le moins possible de connaissance des
autres domaines et de leurs détails internes.

Les domaines peuvent être métier ou techniques. La même règle s'applique
**récursivement à tout niveau**, y compris dans common, security ou un autre
domaine technique situé hors de app. Un sous-ensemble métier ou technique peut
définir ses contrats et son propre impl lorsqu'il possède une responsabilité
cohérente. Ne pas multiplier les sous-packages pour ranger quelques classes
ou reproduire artificiellement une architecture en couches.

**Minimiser les dépendances entre domaines** est un critère de conception.
Le nombre de liens, leur direction et les connaissances qu'ils imposent aident
à décider des frontières. Une séparation qui oblige deux packages à se connaître
en détail est à réexaminer. La réduction des liens reste un objectif raisonné,
sans seuil numérique obligatoire ni interdiction des collaborations nécessaires.

## Domaines communs au front et au back

Avant de choisir un package métier, retrouver les écrans et les services
clients qui consomment le contrat, même si la demande porte uniquement sur le
back. Reprendre le même nom anglais et le même périmètre pour chaque domaine
commun. Si le front manque, partir des contrats disponibles. Lors de son
ajout, appliquer la [même règle côté front](frontend.md#organiser-le-code-par-domaine).

Par exemple, si le catalogue alimente les missions et un annuaire autonome,
placer `CatalogueController`, `CatalogueDto` et le service du catalogue dans
`com.calinfo.myapp.app.catalogue`. Placer les missions dans le package frère
`com.calinfo.myapp.app.assignment`. Pour vérifier une affectation, le domaine
`assignment` peut appeler le contrat public de `catalogue`. Cette utilisation
ne lui donne pas la responsabilité de gérer le catalogue.

La correspondance concerne les domaines métier. Le dossier front `service/`
regroupe un client et ses modèles. Il ne dicte pas l'organisation des classes
JVM. Conserver les frontières de `impl`, éviter les packages sans contenu
et documenter toute différence de périmètre justifiée près du contrat.

## Racine et noms

Tous les packages applicatifs sont sous **com.calinfo.<nomapplication>**, avec
un nom d'application adapté aux conventions de package, en minuscules.
Les segments sont anglais, en minuscules et valides en Java/Kotlin ; ne pas
reprendre les tirets des URL dans les packages. Exemple :
com.calinfo.myapp.app.contact.synchronization.

config, common, security et app sont des exemples de domaines, pas une liste
de répertoires vides à créer systématiquement. app peut regrouper le métier.
Dans ce regroupement, les noms contact, billing, etc. décrivent les domaines.
Préférer une classe dans son domaine à des packages globaux controller, service,
repository ou entity mélangeant tous les domaines.

```text
com.calinfo.myapp
├── MyApplication
├── config
│   ├── AsyncConfig
│   └── SchedulerConfig
├── common
│   ├── Dto
│   ├── Resource
│   ├── DynamicListDto
│   └── exception
│       ├── BusinessException
│       ├── TechnicalException
│       ├── ErrorException
│       └── ApplicationSecurityException
├── security
│   └── token
│       ├── TokenService
│       └── impl
│           └── TokenServiceImpl
└── app
    └── contact
        ├── ContactService
        ├── ContactResource
        ├── ContactNotFoundException
        ├── ContactEntity
        ├── ContactReadRepository
        ├── impl
        │   ├── ContactServiceImpl
        │   ├── ContactWriteRepository
        │   └── ContactConverter
        └── synchronization
            ├── ContactSynchronizationService
            └── impl
                ├── ContactSynchronizationServiceImpl
                ├── ContactSynchronizationScheduler
                └── ContactSynchronizationListener
```

Cet exemple illustre la récursivité dans un domaine métier et dans security.
Un impl unique dans un domaine, ou plusieurs sous-domaines ayant chacun leur
impl, sont possibles. Choisir ce qui réduit la complexité de compréhension et
les dépendances, sans imposer un sous-package pour chaque stéréotype.
Le scheduler placé dans impl illustre ici un mécanisme interne. Son emplacement
se décide au cas par cas : un scheduler utile à la compréhension de la capacité
proposée peut être visible dans le domaine, hors impl.

## Contrats transversaux

Identifier d'abord les types qui peuvent servir à plusieurs domaines, même si
un seul les utilise aujourd'hui. Rechercher leur définition dans le projet
avant d'en créer une. Un second domaine doit pouvoir les réutiliser sans
dépendre du métier qui en a eu besoin le premier.

- Garder les deux [marqueurs de transfert](jvm-stereotypes.md) `Dto` et
  `Resource<T>` **dans le même package partagé**, hors de `impl`. Si `Dto` est
  dans `common`, placer aussi `Resource<T>` dans `common`. L'enveloppe
  générique `DynamicListDto` est également commune. Les types concrets comme
  `ContactResource` restent dans leur domaine.
- Placer les [quatre bases d'exception](jvm-exceptions.md) dans un package
  transversal, par exemple `common.exception`. Une spécialisation propre au
  contact comme `ContactNotFoundException` appartient au domaine `contact`
  et hérite de la base partagée `BusinessException`.

Réutiliser le nom du domaine technique partagé du projet. Le choix de
`common` dans l'exemple illustre cette responsabilité.

## Contrats visibles et périmètre impl

Un package expose les contrats utiles pour comprendre et utiliser ce qu'il
propose : interfaces de service, types échangés, entités et accès de lecture.
Les détails nécessaires au fonctionnement mais inutiles à cette compréhension
vont dans **impl** : implémentations de contrats, repositories d'écriture,
et composants internes associés. Le seul stéréotype Scheduler ne suffit pas
à décider de ce placement : examiner son rôle dans la compréhension du package.

Pour **chaque périmètre P.impl**, aucun code de production situé hors de P.impl
et de ses descendants ne dépend des types qu'il contient. Cette règle concerne
aussi le parent P, ses frères et les autres domaines. Elle s'applique de nouveau
si un sous-ensemble définit une frontière impl plus profonde.

| Dépendance | Règle |
| --- | --- |
| billing vers contact.ContactService | Autorisée si le besoin de collaboration est réel. |
| contact.impl.ContactServiceImpl vers contact.ContactService | Autorisée : l'implémentation réalise le contrat. |
| contact.impl vers synchronization.ContactSynchronizationService | Autorisée via le contrat visible du sous-ensemble. |
| contact ou billing vers contact.impl.ContactServiceImpl | Interdite, y compris pour une injection. |
| contact.impl vers contact.synchronization.impl | Interdite : ce sont deux périmètres internes différents. |
| Un contrat public renvoie ou reçoit un type de son impl | Interdit : cela expose le détail interne. |

Les classes internes peuvent utiliser les contrats non impl extérieurs utiles.
À l'intérieur d'un même périmètre interne, elles peuvent collaborer directement.
La présence de impl dans le nom de deux packages ne leur donne pas un droit
d'accès mutuel. Ne pas masquer une dépendance interdite par un nom pleinement
qualifié, une réflexion ad hoc ou un cast vers l'implémentation.

Pour consommer un service caché, injecter son **interface publique**, jamais sa
classe d'implémentation. La sélection du bean relève de Spring. Son suffixe
Impl est facultatif selon le [pattern des stéréotypes](jvm-stereotypes.md) ;
le package impl et le suffixe de classe Impl sont deux notions distinctes.

Pour **tout contrat Java ou Kotlin**, déclarer les paramètres et les retours
avec les interfaces standard qui suffisent à exprimer le besoin. Par exemple,
exposer `List<T>` pour une liste dont l'implémentation utilise `ArrayList<T>`.
Ainsi, changer de classe concrète ne modifie ni la signature ni ses appelants.
Conserver les types métier précis et les signatures imposées par les bibliothèques.

Le couple interface/implémentation n'est pas imposé à chaque classe. Un service
concret public peut convenir s'il constitue explicitement le contrat exposé et
ne dépend d'aucun impl. Un service utilisé uniquement dans un même périmètre impl
peut aussi rester concret. En revanche, un service caché et consommé depuis
l'extérieur a besoin d'un contrat public ; c'est le cas du CRUD avec repository
d'écriture interne. Ne pas déplacer simplement sa classe hors de impl pour
supprimer l'interface tout en conservant une dépendance au repository interne.

## Entités et repositories

**Les Entity ne vont jamais dans impl.** Elles appartiennent au domaine qui
porte les données et restent accessibles pour les lectures. Cette visibilité
n'autorise pas leur exposition directe par les contrôleurs REST, qui conservent
leurs Resource/Dto et leurs services selon le [pattern CRUD](jvm-services.md).

**Placer les contrats de lecture hors de `impl`.** Ils sont publics et
exclusivement dédiés à la consultation de leur entité. Pour les données
métier relationnelles, privilégier Spring Data JPA et la dérivation par nom
de méthode selon la [fiche des repositories](jvm-repositories.md).
Le contrat sélectionne les opérations de consultation utiles et ne fournit ni
save/delete, ni requête de modification, ni méthode de flush ou autre écriture.
Vérifier aussi les méthodes héritées : nommer une interface ReadRepository ne
retire pas les opérations d'écriture héritées de JpaRepository ou CrudRepository.

**Les repositories permettant l'écriture sont dans impl.** Les autres domaines
demandent une création, une modification ou une suppression au service public,
qui applique le métier et ses transactions dans son implémentation interne.
Une même entité peut donc avoir un contrat de lecture visible et un repository
de persistance interne. Le repository interne peut aussi disposer de lectures ;
ce qui compte est de ne pas publier ses capacités d'écriture.

Les modèles [Java/Kotlin du skill services](../../../.agents/skills/jvm-services/SKILL.md#modèles-java-et-kotlin)
fournissent deux contrats distincts sur le marqueur `Repository` de Spring
Data. `FooReadRepository` déclare `findById` et `findAllByOrderByIdAsc`.
Toute méthode paginée d'un repository Spring Data utilise l'interface
`Pageable`, y compris les recherches filtrées. Dans l'exemple, seul le
service connaît son adaptateur `OffsetPageable`, placé avec lui dans `impl`.
Le contrat public reste utilisable avec toute pagination sans tri qui
respecte le décalage et la taille demandés.
`FooWriteRepository` déclare uniquement `save` et `delete` dans `impl`.
Aucun des deux contrats n'hérite de recherches par exemple ou de tris libres.
Ils ne s'étendent pas mutuellement pour conserver deux beans distincts.
Référence : [sélection des méthodes exposées par Spring Data](https://docs.spring.io/spring-data/commons/reference/repositories/definition.html).

Les contrôleurs ne consomment aucun de ces repositories : ils délèguent aux
services. Les consommateurs de lecture autorisés respectent le domaine, les
droits et le tenant éventuel. Une opération de lecture n'introduit pas
d'écriture cachée. Une entité publique et mutable n'est pas une protection
physique contre l'écriture, notamment lorsqu'elle est gérée par un contexte JPA.
Ne pas modifier ces entités hors du service responsable ni présenter le découpage
ou readOnly comme une garantie d'interdiction en base.

## Configurations et démarrage Spring

Privilégier **com.calinfo.<nomapplication>.config** pour retrouver rapidement
les activations et réglages : asynchrone, scheduling, pools et sécurité.
Une particularité technique, telle que la gestion d'entités de sécurité, reste
dans son domaine technique avec une responsabilité documentée. Cela ne crée
pas une exception générale aux frontières des domaines métier.

Placer la classe de démarrage à la racine applicative et vérifier les scans de
composants, entités et repositories, dont les sous-packages impl. Un scan de
composants élargi n'étend pas à lui seul les scans JPA des entités et repositories.
Le framework
peut découvrir et assembler les beans internes ; un consommateur de production
ne les importe pas pour autant. Une configuration globale ne doit pas importer
ni instancier directement une classe cachée dans un autre impl.

Si une fabrique de beans doit nommer des types internes, conserver cet assemblage
technique dans le même périmètre impl, découvert par le scan. Les activations et
paramètres lisibles restent dans config ; documenter le lien dans sa configuration
publique. Ne pas déplacer le métier vers config ni publier les détails pour
contourner la règle. Pour une infrastructure déjà intégrée, préserver les beans
et qualifier leur routage réel avant de déplacer ses configurations.
Référence : [racine applicative et découverte Spring Boot](https://docs.spring.io/spring-boot/reference/using/structuring-your-code.html).

**Le placement d'un scheduler est une décision au cas par cas**, commune à Java
et Kotlin. Il va dans impl s'il constitue un détail interne inutile pour
comprendre la fonctionnalité proposée. Il peut rester hors impl si son rôle
périodique aide à comprendre ce que le package fait et propose.

| Exemple fourni | Placement possible et raison |
| --- | --- |
| Nettoyage de la base ou d'une entité appartenant au domaine concerné | Dans impl lorsque cette maintenance est un détail interne du domaine. |
| Appel périodique à un service externe | Hors impl lorsque connaître cette interaction périodique est nécessaire pour comprendre le fonctionnement du package. |

Ces exemples guident le raisonnement sans rendre tout nettoyage interne ou tout
appel externe public. Documenter le rôle retenu ; ni Scheduled ni le suffixe
Scheduler ne dictent le package. Un scheduler visible ne peut pas pour autant
référencer un repository ou service caché dans impl : il consomme les contrats
visibles nécessaires, comme tout autre type extérieur.

Si le scheduler est caché dans impl, le listener qui référence directement sa
classe appartient au même périmètre interne. Un listener externe utilise un
contrat public approprié, sans nommer le scheduler caché. Si le scheduler est
visible hors impl, le listener peut être dans un autre package autorisé.
La relance conserve dans tous les cas l'appel au point d'entrée proxifié portant
Scheduled, SchedulerLock et HealthcheckScheduler, selon le
[pattern scheduler](java-scheduler.md).

## Adapter la visibilité au langage

En Java, package-private limite l'accès au package exact, pas à toute une
arborescence : un sous-package est un autre package. Employer la visibilité
minimale compatible avec les usages et les proxys. Une classe interne peut
devoir être public pour fonctionner ; son emplacement impl reste une frontière
architecturale à respecter, et non une barrière automatique de compilation.

En Kotlin, internal limite la visibilité au **module de compilation**, pas au
package ni au domaine. private au niveau d'un fichier limite l'accès à ce fichier.
Choisir une visibilité appropriée sans prétendre que ces mots-clés interdisent
les imports entre packages du même module. Conserver les open requis pour les
proxys Spring/JPA ; la règle de package est indépendante de cette adaptation.
Référence : [visibilités Kotlin](https://kotlinlang.org/docs/visibility-modifiers.html).

Les déclarations package, imports et chemins des sources suivent le langage
du module, sous la même racine com.calinfo. En Kotlin, les fonctions et types
de fichier respectent aussi ces frontières ; une fonction top-level ne sert pas
à rendre accessible un détail impl depuis un autre package.

## Choisir un découpage peu couplé et le vérifier

Avant d'ajouter un package ou une dépendance, identifier sa responsabilité et
les contrats qu'il expose, puis regarder les liens entrants et sortants :

- Regrouper ce qui change ensemble et peut être compris comme une capacité
  cohérente ; nommer le domaine selon cette responsabilité.
- Limiter les types et connaissances d'autres domaines nécessaires aux contrats.
  Réutiliser une collaboration nécessaire, éviter les cycles et les chaînes de
  connaissance des détails de plusieurs domaines.
- Si les liens se multiplient, réexaminer la frontière ou la responsabilité
  partagée. Ne pas seulement ajouter une interface vide, dupliquer les données
  ou déplacer le couplage dans common pour diminuer un compteur d'imports.
- common contient des éléments réellement génériques et partagés ; il ne devient
  pas un regroupement de règles métier ou de dépendances de tous les domaines.
- Documenter en français le rôle du domaine, ses contrats et ses collaborations
  nécessaires près des types ou dans sa documentation technique. Java peut
  employer package-info.java ; Kotlin des KDoc et la documentation du domaine.

À la revue, vérifier les dépendances de production, les signatures publiques,
les types génériques, héritages, annotations et exceptions, ainsi que les
paramètres d'injection et les accès aux repositories, pas seulement les
imports explicites. Utiliser les vérifications d'architecture déjà présentes
si le projet en possède ; ne pas imposer un nouvel outil pour une simple fiche.
Les tests internes peuvent nommer les implémentations pour les vérifier sans
créer une dépendance de production. Après déplacement, compiler et tester la
découverte Spring, les proxys, les transactions et le comportement concerné.
