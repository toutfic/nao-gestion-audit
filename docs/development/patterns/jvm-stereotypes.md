# Pattern : stéréotypes et nommage des classes Java/Kotlin

## Décider du rôle avant d'écrire le type

Choisir aussi l'emplacement selon le [pattern des packages](jvm-packages.md) :
domaine métier ou technique sous com.calinfo.nomapplication, contrats visibles,
détails impl et dépendances réduites. Le suffixe de classe ne remplace pas cette
frontière ; les mêmes règles récursives valent en Java et Kotlin.

Avant de créer une classe, interface ou object, identifier sa responsabilité et
son stéréotype sémantique, puis choisir un nom anglais en PascalCase avec le
suffixe correspondant, éventuellement suivi de Impl pour l'implémentation d'une
interface. Le rôle découle du comportement et de l'usage, pas du
seul dossier ou de l'annotation Spring. Un Wrapper annoté Component reste un
Wrapper ; une classe Context à méthodes statiques reste un Context.

Si plusieurs rôles distincts sont mêlés, clarifier leurs responsabilités plutôt
qu'accumuler des suffixes. Une Resource est un cas particulier de Dto et conserve
le suffixe Resource, sans ajouter Dto. Une classe sans stéréotype pertinent garde
un nom métier précis : ne pas inventer Generic, Helper, Component ou Dto pour
remplir une case. La présence de champs ne suffit pas à en faire un DTO.
Pour distinguer Resource d'une composante, examiner d'abord le cycle de vie
métier dans le système modélisé, puis l'identité et le contrat technique.

Appliquer ce choix à chaque nouveau type et lors d'une modification pertinente.
Pour un type existant, vérifier les références, contrats publics, sérialisations
et usages par réflexion avant un renommage. Ce pattern ne demande pas une
campagne de renommage des composants déjà livrés hors du périmètre traité.

## Suffixes anglais

Le suffixe **Dto** suit les exemples FooDto et BarApiDto : ce n'est pas DTO tout
en majuscules dans le nom de classe. Les noms des marqueurs Dto et Resource sont
fixes ; ils ne deviennent pas DtoDto ou ResourceResource.

| Stéréotype | Suffixe | Exemple | Responsabilité |
| --- | --- | --- | --- |
| DTO | Dto | InvoiceDto | Transporte des données entre couches ou composants, sans identité de ressource obligatoire. |
| Ressource | Resource | InvoiceResource | Représente un concept auquel le modèle métier reconnaît un cycle de vie propre dans le SI ; son identité est ensuite portée par Resource<T>. |
| Entité | Entity | InvoiceLineEntity | Porte l'état persistant et son mapping de stockage. Une entité n'est pas automatiquement une ressource exposée. |
| Factory | Factory | ClientFactory | Crée ou sélectionne des objets complets selon des critères explicites. |
| Helper | Helper | ExportHelper | Aide un traitement au moyen d'une instance, éventuellement avec un état propre à celle-ci. |
| Utilitaire | Utils | TextUtils | Regroupe des propriétés et méthodes statiques/partagées, sans état propre à chaque usage. |
| Contrôleur | Controller | InvoiceController | Reçoit l'entrée typée et délègue au service, sans intelligence métier, transaction ou repository. |
| Repository | Repository | InvoiceReadRepository | Manipule une entité de référence selon les [règles de persistance](jvm-repositories.md). |
| Service | Service | InvoiceService | Porte les règles et l'orchestration métier ; ses transactions dépendent des opérations. |
| Configuration | Config | CacheConfig | Assemble et configure les composants. Le suffixe Configuration déjà employé dans le dépôt reste reconnu pour l'existant. |
| Composant générique | Component | RoutingComponent | Composant dont le rôle réel est générique et ne correspond pas à un stéréotype plus précis. Une annotation Component seule ne suffit pas à choisir ce suffixe. |
| Scheduler | Scheduler | InvoiceReminderScheduler | Point d'entrée d'un traitement planifié, selon le pattern scheduler. |
| Événement | Event | InvoicePaidEvent | Porte l'information ou la demande publiée pour un événement. |
| Listener | Listener | InvoicePaidListener | Reçoit un événement et route son traitement. |
| Constantes | Constants | InvoiceConstants | Regroupe uniquement des champs constants statiques et finaux, sans état d'instance. |
| Contexte du thread | Context | TenantContext | Conserve l'information du thread courant à l'aide de ThreadLocal et définit son nettoyage. |
| Convertisseur | Converter | InvoiceConverter | Copie les propriétés d'un objet vers un autre sans intelligence métier ; ce type n'est pas une classe injectée. |
| Exception | Exception | InvoiceValidationException | Représente une situation d'erreur. |
| Gestionnaire d'exceptions | ExceptionHandler | InvoiceExceptionHandler | Traduit ou traite les exceptions à une frontière définie. |
| Intercepteur | Interceptor | RequestInterceptor | Intercepte un point d'appel pour appliquer un comportement transversal. |
| Wrapper | Wrapper | RetrofitServiceWrapper | Enveloppe une cible et adapte ou enrichit ses appels par composition ou délégation. |
| Resolver | Resolver | TenantResolver | Détermine une valeur ou un composant à partir d'un contexte et de règles de résolution. |
| Builder | Builder | InvoiceBuilder | Construit un objet par étapes chaînables à partir d'un point d'entrée statique/companion. |

La liste reste extensible à des rôles réellement définis, par exemple
InvocationHandler ou Properties. Ne pas forcer l'un des suffixes ci-dessus sur
un rôle différent.

### Implémentation d'une interface : suffixe Impl

**Impl est un suffixe technique final autorisé pour la classe qui implémente
une interface et porte son code concret.** Il peut suivre tous les stéréotypes
concernés, pas seulement Service : Component, Builder, Factory ou un autre rôle.
Le rôle sémantique se lit avant Impl et reste soumis aux règles du tableau.

| Interface définissant le contrat | Classe d'implémentation possible | Rôle conservé |
| --- | --- | --- |
| FooService | FooServiceImpl | Service |
| FooApiService | FooApiServiceImpl | ApiService, uniquement si cette responsabilité est nécessaire |
| FooComponent | FooComponentImpl | Component |
| FooBuilder | FooBuilderImpl | Builder |
| FooFactory | FooFactoryImpl | Factory |

En Java, la classe déclare implements FooService ; en Kotlin, elle déclare
: FooService. Les mêmes conventions s'appliquent aux autres interfaces.
Le schéma de nom est donc **nom du contrat + Impl**, avec le stéréotype toujours
présent dans ce nom. FooApiServiceImpl conserve Api immédiatement avant Service.

**Le couple interface/implémentation n'est pas obligatoire.** FooService peut
être directement une classe concrète, sans interface FooService ni classe
FooServiceImpl séparées. Il en va de même pour les autres rôles. Choisir une
interface pour un besoin de contrat ou d'architecture du projet, pas pour
fabriquer systématiquement un fichier Impl supplémentaire.

Cette option reste soumise à la frontière impl : un service caché et consommé
de l'extérieur expose une interface hors impl et garde son code dans impl.
Une classe concrète publique ne peut pas importer les détails internes de son
propre domaine, notamment un repository d'écriture. Les entités et repositories
de lecture sont hors impl ; les repositories d'écriture restent internes.

Le suffixe Impl reste facultatif pour les implémentations et ne s'ajoute pas
automatiquement à toute classe déclarant une interface, notamment un marqueur
Dto ou Resource. Lorsqu'il est retenu, ne pas remplacer le stéréotype par Impl
et ne pas imposer un renommage vers DefaultFooService pour l'éviter. Vérifier
les usages et les conventions du projet avant de renommer un type existant.

## Emplacement des contrats partagés en Java et Kotlin

Placer les deux interfaces `Dto` et `Resource<T>` **dans le même package
transversal**, par exemple `com.calinfo.myapp.common`. Si `Dto` y existe déjà,
y placer aussi `Resource<T>`. Réutiliser ces contrats dans tous les domaines.
L'enveloppe générique `DynamicListDto` les rejoint. Les types concrets comme
`InvoiceDto` et `InvoiceResource` restent dans leur domaine métier.

Les [bases d'exception](jvm-exceptions.md), dont `BusinessException`, relèvent
elles aussi du socle commun, par exemple `common.exception`. Seules leurs
spécialisations propres à un domaine y sont définies. Voir les
[règles de placement](jvm-packages.md).

## Marqueurs corrigés en Java

Chaque interface publique est dans son propre fichier :

```java
import java.io.Serializable;

/** Marqueur sémantique des objets de transfert, avec le contrat JVM Serializable. */
public interface Dto extends Serializable {
}
```

```java
/** Porte l'identité d'un concept préalablement reconnu comme ressource par le modèle métier. */
public interface Resource<T> extends Dto {
    T getId();
    void setId(T id);
}
```

Une interface Java **extends** une autre interface ; elle n'utilise pas
implements. Le setter a un type de retour **void** et se termine par un
point-virgule. Il n'est pas nécessaire de répéter public sur les méthodes d'une
interface. Le type générique T représente le type d'identifiant choisi par le
métier ; ne pas ajouter une contrainte générique absente de ce contrat.

Dto ne déclare aucune méthode métier. Son héritage de Serializable exprime un
contrat de sérialisation JVM ; il ne rend pas automatiquement sérialisables
tous les objets référencés et ne choisit pas le format JSON de l'API. Si une
sérialisation Java est effectivement utilisée, vérifier le graphe réel des données.

Les classes concrètes Java Dto et leurs sous-types, dont Resource, utilisent
**Lombok Getter et Setter, jamais Data**. Préserver tout accesseur déjà écrit et
sa règle métier ; générer seulement ce qui manque, sans ajouter une copie de la
même méthode. Les annotations de classe conviennent aux champs non statiques ;
on peut désactiver localement la génération d'un accesseur si nécessaire.

Vérifier les réglages Lombok hérités : un mode fluent ou chain ne doit pas
remplacer getId() ou changer le retour void de setId(T). Conserver une forme
JavaBean compatible avec l'interface. Les serialVersionUID des exemples sont
des détails de sérialisation, pas des propriétés métier à exposer.

Data n'est pas retenu, car il génère aussi d'autres comportements comme equals,
hashCode et toString ; ces décisions ne sont pas impliquées par le seul rôle DTO.
Cette convention mutable ne demande pas de créer des records Java à la place
des classes Getter/Setter. Les modèles sont
[Dto](../../../.agents/skills/jvm-stereotypes/assets/Dto.java.template),
[Resource](../../../.agents/skills/jvm-stereotypes/assets/Resource.java.template),
[exemple DTO](../../../.agents/skills/jvm-stereotypes/assets/ExampleDto.java.template)
et [exemple Resource](../../../.agents/skills/jvm-stereotypes/assets/ExampleResource.java.template).

## Adaptation Kotlin et modules mixtes

Pour des marqueurs natifs Kotlin :

```kotlin
import java.io.Serializable

/** Marqueur de transfert sans méthode métier. */
interface Dto : Serializable

/** Porte l'identité de la ressource reconnue dans le modèle, avec les deux accesseurs JVM. */
interface Resource<T> : Dto {
    var id: T
}
```

Une implémentation native utilise override var id. Le paramètre T est invariant :
le contrat lit et écrit la valeur. La nullabilité du type d'identifiant dépend
du cycle de vie métier ; le contrat ne force pas une valeur fictive pour une
ressource en cours de création. Le contrôle d'un identifiant requis à l'exposition
appartient aux règles et à la validation du projet.

Pour les accesseurs des DTO, Kotlin utilise ses propriétés natives. Une data
class peut convenir à un DTO Kotlin selon sa sémantique ; l'interdiction de
Lombok Data en Java n'interdit pas la syntaxe data class de Kotlin. Ne pas
générer automatiquement des comportements incompatibles avec les données portées.

Si Resource provient déjà d'une **interface Java**, ne pas supposer que
override var id implémente ses méthodes. Utiliser explicitement override fun
getId() et setId(...), avec un champ de stockage nommé autrement pour éviter une
collision de signatures JVM. Ne pas redéclarer les marqueurs dans les deux
langages sous le même nom de classe JVM. En compilation mixte, vérifier la
visibilité des accesseurs Lombok pour Kotlin, via le pipeline d'annotation
processing ou l'outillage Kotlin/Lombok du projet.

Modèles : [Dto Kotlin](../../../.agents/skills/jvm-stereotypes/assets/Dto.kt.template),
[Resource Kotlin](../../../.agents/skills/jvm-stereotypes/assets/Resource.kt.template),
[exemple DTO Kotlin](../../../.agents/skills/jvm-stereotypes/assets/ExampleDto.kt.template),
[exemple Resource Kotlin](../../../.agents/skills/jvm-stereotypes/assets/ExampleResource.kt.template)
et [interopérabilité avec Resource Java](../../../.agents/skills/jvm-stereotypes/assets/ExampleResourceInterop.kt.template).

## Identifier une ressource : cycle de vie métier et contexte

Le contenu de l'[article sur l'identification d'une ressource REST](https://www.linkedin.com/pulse/comment-identifier-une-ressource-rest-david-alexis/)
a été fourni dans une capture par l'utilisateur. Les principes utiles sont
consignés ici : appliquer le pattern ne demande ni accès à LinkedIn ni au fichier
temporaire de la capture.

**La question principale est : le système que nous modélisons reconnaît-il à cet
objet un cycle de vie métier qui lui est propre ?** Cette décision dépend du
contexte du SI et de son architecture. Un même concept peut être une ressource
dans un système et une simple composante dans un autre.

### Exemple Personne et Adresse de l'article

L'article part d'une Personne associée à une Adresse, puis fait varier le rôle
de cette adresse selon le SI. Les noms de code restent en anglais :

| Contexte métier | Qualification d'Adresse | Nommage de la représentation | Relation conceptuelle illustrée |
| --- | --- | --- | --- |
| L'adresse est gérée pour elle-même, avec son cycle de vie propre ; c'est notamment pertinent dans un SI postal | Ressource autonome dans ce modèle | AddressResource, ou AddressApiResource pour un contrat externe | Agrégation : l'adresse est considérée comme une ressource distincte. |
| L'adresse constitue une information de la Personne et suit son cycle de vie, sans autonomie métier dans ce SI | Composante de la Personne | AddressDto, ou AddressApiDto pour un contrat externe, si elle est représentée comme objet de transfert ; sinon un nom métier tel que Address | Composition : l'adresse est une composante du parent. |

Dans le deuxième cas, une PersonResource ou PersonApiResource peut contenir
cette représentation d'adresse sans lui inventer un identifiant de ressource.
Une composante ne devient pas automatiquement un DTO : ce suffixe correspond
à son usage comme objet de transfert. La cardinalité de l'association reste
celle du modèle métier du projet.

Les relations d'agrégation/composition illustrent le choix conceptuel. Elles ne
prescrivent pas automatiquement une table, une cascade de persistance, un
repository ou un endpoint supplémentaire. Une route imbriquée ou dédiée peut
refléter un contrat existant, mais sa forme ne tranche pas à elle seule le rôle.

### Démarche avant de choisir Resource ou Dto

1. Lire les règles métier et les décisions d'architecture existantes : existence
   du concept, dépendance au parent, usages et opérations propres.
2. Déterminer si son cycle de vie est propre au concept dans ce SI, ou s'il est
   entièrement celui d'un autre objet. Les possibilités de création, modification
   et suppression, ainsi que le comportement au retrait du parent, aident à
   expliciter ce choix ; un indice isolé n'est pas un automatisme de classement.
3. Pour une ressource ainsi reconnue, choisir son identité puis appliquer
   Resource<T> et le suffixe Resource. Pour une composante transférée, appliquer
   Dto et son suffixe sans créer d'identifiant artificiel pour satisfaire une
   interface. Entity qualifie la persistance, pas l'autonomie de la ressource.
4. Consigner la raison du choix près du type ou dans la documentation du domaine.
   Si l'architecture ne permet pas de trancher une ambiguïté déterminante,
   expliciter la question métier restante plutôt que déduire un rôle du stockage.

**Un champ id, une clé primaire, une table, une annotation de persistance ou une
URL ne suffisent pas à prouver un cycle de vie propre.** Une Entity n'est donc
pas automatiquement une Resource. Inversement, une ressource n'est pas tenue
de refléter directement une table.

### Conséquence commune à Java et Kotlin

Le choix métier précède le marqueur et le nom. Les contrats getId()/setId() en
Java et var id en Kotlin natif réalisent l'identité après cette qualification ;
ils ne la décident pas. Conserver les règles d'interopérabilité décrites plus
haut si le marqueur Java est utilisé depuis Kotlin.

L'obligation des accesseurs est **la convention de ce projet** pour les types
modélisés Resource<T>, et non une obligation universelle d'ajouter un champ id
dans toute réponse REST. Ne pas confondre l'identité choisie avec l'obligation
de reprendre directement une clé primaire de base de données. Le cadre général
ressource/identité est également décrit par
[Fielding, ressources et identifiants](https://ics.uci.edu/~fielding/pubs/dissertation/rest_arch_style.htm#sec_5_2_1_1).

## Frontière des API exposées

Avant de nommer les types, identifier **qui dépend du contrat HTTP** et qui
maîtrise le déploiement des clients. Une intégration destinée à une application
tierce que l'équipe ne contrôle pas engage la compatibilité de ce contrat.
C'est ce besoin d'exposition qui justifie le marqueur `Api`.

| Consommateur | Route | Noms |
| --- | --- | --- |
| Front de l'application, même avec une documentation Swagger ou ReDoc | `/api/v1/invoices` | `InvoiceController`, `InvoiceResource`, `InvoiceFilterDto`, `InvoiceService` |
| Application partenaire dépendant d'un contrat publié | `/api/v1/exposed/invoices` | `InvoiceApiController`, `InvoiceApiResource`, `InvoiceFilterApiDto`, éventuellement `InvoiceApiService` |

Ni le préfixe `/api`, ni une annotation Spring, ni une documentation OpenAPI,
ni le mode de déploiement ne prouvent cette exposition. Pour un nouvel écran
sans contrat tiers identifié, conserver les noms internes et la route interne.
Si les deux usages coexistent, isoler le contrat publié du modèle du front afin
qu'une évolution de l'écran ne change pas le contrat partenaire. Le service
métier peut être partagé.

Pour les types propres au contrat externe, former le nom avec
**base métier + Api + stéréotype**. N'introduire que les rôles nécessaires.

| Objet de la frontière exposée | Exemple |
| --- | --- |
| DTO de requête/réponse | InvoiceFilterApiDto |
| Ressource reconnue par son cycle de vie métier et identifiée | InvoiceApiResource |
| Contrôleur exposé | InvoiceApiController |
| Service propre à cette frontière, seulement s'il est nécessaire | InvoiceApiService |

Le marqueur s'arrête à ces **quatre rôles**. Le moteur derrière cette frontière
conserve InvoiceService, InvoiceRepository, InvoiceBuilder, InvoiceConverter,
etc. Ne pas propager Api aux repositories, builders, factories, listeners ou
autres rôles internes. Une Resource garde ce rôle spécifique, même si elle
hérite du marqueur Dto : InvoiceApiResource, pas InvoiceApiResourceDto.

Exception de nom demandée pour le contrat de listes : **DynamicListDto** est
l'enveloppe générique commune aux contrôleurs et services, conservée sous ce
nom sans Api. Ses éléments métier suivent les règles habituelles de frontière.
Le [pattern URL et pagination](jvm-rest-api.md) précise les routes autonomes ou
via un parent, ainsi que le retour paginé data/count. Un identifiant local
permettant d'adresser une composante ne suffit pas à en faire une Resource.

### ApiService facultatif : mesurer le besoin

**Un ApiService n'est pas une couche obligatoire pour chaque contrôleur, URL,
ressource ou service métier.** Le créer lorsqu'il porte une responsabilité
réelle de la frontière API qui n'est pas déjà correctement couverte, par exemple
une orchestration spécifique ou une unité de travail transactionnelle commune.
S'il ne fait que transmettre un appel sans responsabilité supplémentaire,
le contrôleur peut appeler directement le service existant.

| Situation | Organisation possible |
| --- | --- |
| FooService couvre déjà le cas d'usage et sa frontière transactionnelle | FooApiController appelle FooService ; aucun FooApiService à créer par convention. |
| Deux services doivent participer ensemble à une même unité de travail, et cette orchestration appartient à la frontière API | FooApiController appelle FooApiService, qui ouvre ou rejoint la transaction puis appelle les deux services. |
| Une orchestration métier commune est déjà portée par un autre service ou doit servir d'autres points d'entrée | Réutiliser ou définir ce rôle métier en Service ; la transaction seule n'impose pas le marqueur Api. |

Dans le deuxième cas, une méthode publique de FooApiService peut porter
**Transactional avec propagation REQUIRED**. Si aucune transaction n'existe,
elle en ouvre une ; les deux méthodes des services appelés, également REQUIRED,
la rejoignent. Leurs annotations ne signifient donc pas qu'elles conservent
chacune une transaction physique indépendante lorsqu'une transaction englobante
existe. En son absence, deux appels successifs peuvent chacun ouvrir et terminer
leur propre transaction, ce qui ne constitue pas une unité atomique commune.

Cette participation commune suppose des appels par les beans proxifiés Spring,
synchrones sur le même thread, avec le même gestionnaire transactionnel et des
ressources compatibles. Une propagation REQUIRES_NEW ou un passage asynchrone
ne réalise pas ce partage. Définir les règles de rollback du cas d'usage et
laisser remonter les erreurs qui doivent annuler l'ensemble ; vérifier en test
que l'échec de la seconde opération annule aussi les effets de la première.

L'exemple s'applique à Java et Kotlin ; en Kotlin, garder les classes/fonctions
transactionnelles proxifiables selon le guide du projet. Le nom ApiService
n'impose pas une transaction à toutes ses méthodes : elle est définie seulement
si l'opération le nécessite. Avant toute création, justifier le besoin de cette
responsabilité et vérifier si elle peut déjà être couverte par l'existant.

Références : [propagation transactionnelle Spring](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/tx-propagation.html)
et [transactions déclaratives et proxys](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html).

Les frontières contrôleur/service/repository, les transactions par opération et
l'homogénéité des méthodes et des URL sont détaillées dans le
[pattern contrôleurs, services et CRUD](jvm-services.md). Le contrôleur reçoit
des Resource/Dto typés via Spring et appelle le service approprié hors transaction.
Le service utilise des Converter pour les correspondances vers les entités.

## Distinctions de responsabilité

- **Helper / Utils** : un Helper peut avoir des propriétés propres à son
  instance et un cycle de vie lié à son créateur ou à son conteneur. En Java,
  toutes les propriétés et méthodes d'un Utils sont statiques ; le constructeur
  est privé. Le garbage collector ne fournit pas un mécanisme de fermeture
  déterministe pour un Helper qui posséderait des ressources à libérer.
- **Utils Kotlin** : employer un object ou des fonctions de fichier adaptées
  à une utilisation partagée. Les membres d'un object ne sont pas tous des
  méthodes statiques JVM ; utiliser JvmStatic/JvmField lorsque l'accès Java
  statique fait partie du contrat. Ne pas créer d'état par instance d'usage.
- **Constants** : une classe Java ne contient que des champs static final,
  sans état d'instance. Kotlin utilise un object et const val pour les valeurs
  compilables ; pour d'autres valeurs constantes, employer val et une forme
  d'exposition JVM adaptée. Une référence finale ne rend pas un objet mutable
  immuable : préserver la sémantique de constante de la valeur référencée.
- **Context** : le rôle explicite est de conserver une information du thread
  courant via ThreadLocal. Définir l'installation, la restauration imbriquée
  éventuelle et le nettoyage en finally, notamment pour les threads réutilisés.
  La propagation vers une tâche asynchrone demande une décision explicite.
- **Converter** : transforme un objet en un autre selon une correspondance
  documentée de propriétés, sans intelligence métier, validation métier,
  accès aux données, résolution du contexte ou orchestration.
  Le service décide des règles et instancie directement son convertisseur.
  La comparaison avec Dozer décrit le mapping sans prescrire cette bibliothèque.
  **Un Converter ne peut pas être une classe injectée**,
  en Java comme en Kotlin. Ne pas le déclarer comme composant injectable par
  Component, Service ou une méthode Bean, et ne pas l'injecter comme dépendance
  par constructeur, champ ou setter. Cette règle définit son mode d'utilisation ;
  elle ne transforme pas à elle seule son rôle sémantique en Utils.
- **Wrapper** : enveloppe une cible et adapte ou enrichit ses appels tout en
  conservant un contrat d'utilisation. Il peut déléguer directement ou fournir
  un proxy dynamique. Dans l'exemple avec CacheManager, la création du proxy
  et le handler ajouté portent ce rôle ; Component décrit son enregistrement
  Spring. Le constructeur injecte les dépendances, le résultat reste typé,
  l'interface est validée et son classloader est employé. Le handler reste
  explicitement un composant à fournir dans le projet cible.
- **Resolver** : résout une information ou un composant à partir de critères
  et d'un contexte, par exemple le tenant d'une requête HTTP. Définir la règle
  de résolution et le comportement si aucun résultat ou plusieurs résultats
  conviennent.
- **Builder** : fournit une entrée statique builder() en Java ou une entrée du
  companion object en Kotlin, puis des méthodes chaînables retournant le builder,
  et build() qui restitue l'objet construit. JvmStatic expose l'entrée Kotlin
  sous forme statique pour Java si requis. Il porte l'état de construction de
  son instance ; ce n'est pas un Utils. Une Factory produit plutôt un objet
  complet à partir d'une opération de création ou de sélection.

Exemples typés : wrapper [Java](../../../.agents/skills/jvm-stereotypes/assets/ServiceWrapper.java.template)
et [Kotlin](../../../.agents/skills/jvm-stereotypes/assets/ServiceWrapper.kt.template),
builder [Java](../../../.agents/skills/jvm-stereotypes/assets/ExampleBuilder.java.template)
et [Kotlin](../../../.agents/skills/jvm-stereotypes/assets/ExampleBuilder.kt.template).

## Vérifier le choix

Toute exception personnalisée appartient à l'une des quatre bases RuntimeException
du [pattern exceptions](jvm-exceptions.md), directement ou par spécialisation :
BusinessException, TechnicalException, ErrorException et ApplicationSecurityException.
Les sous-types métier portent des codes traduisibles. ErrorException signifie
branche normalement impossible ; son nom n'impose pas l'arrêt de l'application.

La revue de chaque type vérifie son rôle réel, son suffixe anglais éventuellement
suivi de Impl, le choix
Java/Kotlin, le périmètre Api éventuel et le contrat des marqueurs. Pour les
types candidats à Resource, vérifier le choix de cycle de vie dans le SI et
la distinction avec une composante, avant la présence de l'identifiant. Pour les
DTO Java, vérifier Lombok et les accesseurs manuels. Pour un module mixte,
compiler le contrat de Resource dans les deux sens et vérifier sa mutabilité.
Tester les comportements affectés : sérialisation réellement utilisée,
conversion, délégation du wrapper, produit du builder ou nettoyage du Context.
Un contrôle de suffixe seul ne prouve pas la bonne responsabilité.

Références techniques : [Lombok Getter/Setter](https://projectlombok.org/features/GetterSetter),
[comportements supplémentaires de Data](https://projectlombok.org/features/Data),
[interopérabilité Kotlin/JVM](https://kotlinlang.org/docs/java-to-kotlin-interop.html)
et [limite des propriétés Kotlin face aux accesseurs d'une interface Java](https://youtrack.jetbrains.com/projects/KT/issues/KT-6653/Kotlin-properties-do-not-override-Java-style-getters-and-setters).
