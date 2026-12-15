# Pattern : contrôleurs, services et CRUD Java/Kotlin

## Répartir les responsabilités

Ce pattern s'applique à la création ou à la modification d'un contrôleur, d'un
service, d'un CRUD ou d'une conversion entre objet de transfert et entité.
Lire aussi les [stéréotypes](jvm-stereotypes.md) avant de nommer les types.
Le [pattern des packages](jvm-packages.md) fixe le domaine, les frontières impl
et la séparation entre lecture visible et écriture interne.
La [gestion des exceptions](jvm-exceptions.md) définit les bases RuntimeException,
leurs sous-types métier, les handlers et les conséquences transactionnelles.
Pour les routes, statuts HTTP, composantes et listes paginées, lire le
[pattern URL et pagination](jvm-rest-api.md).
Les règles sont communes à Java et Kotlin avec Spring ; la syntaxe et les
modèles suivent le langage du module.

| Couche | Responsabilité | Frontière à respecter |
| --- | --- | --- |
| Controller / ApiController | Adapter l'entrée HTTP, recevoir les objets désérialisés et appeler le service approprié. | Aucune intelligence métier, transaction, dépendance à un repository ou conversion vers une entité. |
| Service / ApiService si nécessaire | Exécuter les règles métier et orchestrer les opérations du cas d'usage. | Définir les transactions selon le besoin réel ; ne pas créer systématiquement un ApiService. |
| Repository | Lire ou écrire une entité de référence selon les [règles de persistance](jvm-repositories.md). | Lecture visible hors impl. Écriture dans impl via le service. Aucun repository dans le contrôleur. |
| Converter | Copier les propriétés entre représentations selon un mapping explicite. | Aucune intelligence métier ni injection ; pas d'accès aux données ou d'orchestration. |
| Resource / Dto | Porter les données échangées ; Resource représente un concept reconnu par son cycle de vie métier. | Ne pas exposer directement une Entity pour éviter d'écrire la conversion. |
| Entity | Porter l'état persistant et son mapping de stockage. | Ne pas confondre identité persistée et contrat d'entrée HTTP. |
| ExceptionHandler | Traduire les erreurs à la frontière HTTP. | Ne pas prendre en charge le métier ou les transactions. |

Pour tous les contrats, appliquer la [règle des signatures](jvm-packages.md#contrats-visibles-et-périmètre-impl).
Privilégier les interfaces standard adaptées pour les paramètres et retours.
Les méthodes des modèles illustrent un cas d'usage. Adapter leurs noms, leurs
critères et leur ordre métier à chaque besoin.

## Contrôleur : entrée typée et délégation

Distinguer d'abord le front de l'application du contrat publié pour des
applications tierces hors de notre contrôle. Seul le second porte `Api` et
le segment `exposed`. Dans les URL, chaque nom de ressource reste toujours
au pluriel, y compris devant `/{id}` ou `/current`. Déclarer la collection sur
la classe et les chemins relatifs sur les méthodes selon le [pattern HTTP](jvm-rest-api.md).

Le contrôleur est un passe-plat. Spring désérialise le corps de la requête dans
un Resource ou Dto déclaré avec `@RequestBody` ; le contrôleur transmet cet objet
et les paramètres utiles au bon service. Il adapte les chemins, paramètres et
statuts HTTP, sans décider des règles métier, vérifier l'existence d'une entité
ou orchestrer plusieurs opérations métier.

Privilégier les objets typés aux corps JSON reçus comme String, JsonNode,
JSONObject ou Map générique. Ne pas parser manuellement un JSON pour appeler
un service. Une charge réellement dynamique peut justifier une autre forme,
en suivant le contrat existant et en documentant cette nécessité ; cela ne doit
pas devenir le choix par défaut pour un schéma connu.

La validation structurelle avec `@Valid`, si le projet l'utilise, reste une
adaptation d'entrée. Les validations métier, l'autorité de l'identifiant et les
décisions sur les objets persistés appartiennent au service. Les mécanismes
transversaux HTTP et de sécurité du projet gardent leur rôle ; le contrôleur
ne réimplémente pas ces mécanismes dans chaque méthode.

**Le contrôleur reste hors transaction.** Aucune annotation transactionnelle
sur sa classe ou ses méthodes, aucune transaction héritée ou déjà ouverte par
son appelant. Ne pas déplacer la transaction dans un filtre ou un intercepteur
qui engloberait le contrôleur. La transaction utile commence à l'appel du
service proxifié. Ne pas ajouter NOT_SUPPORTED au contrôleur pour masquer une
frontière transactionnelle incorrecte.

Le contrôleur ne déclare, n'implémente, n'injecte et n'appelle aucun repository.
Il n'instancie pas non plus le convertisseur pour produire des entités.
Les erreurs remontent au mécanisme ExceptionHandler du projet ; éviter les
try/catch métier et les réponses fabriquées cas par cas dans le contrôleur.

Référence : [désérialisation RequestBody et validation Spring MVC](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-methods/requestbody.html).

## Service : règles métier, conversion et transaction adaptée

Le service porte l'intelligence métier : autorisations métier, validations,
existence des objets, règles sur les identifiants, orchestration et accès aux
repositories selon le cas d'usage. Injecter ses dépendances Spring par
constructeur. Les méthodes de service renvoient les Resource/Dto adaptés au
contrat, sans obliger le contrôleur à accéder aux entités.

Pour transformer un Resource ou Dto en Entity, ou restituer une représentation,
**passer par une classe Converter**. Le service décide d'abord quelles données
et relations sont autorisées ; le convertisseur applique la correspondance.
Instancier ce dernier directement, par exemple dans un champ final initialisé
par `new FooConverter()` en Java ou `private val fooConverter = FooConverter()`
en Kotlin. Il n'est ni un bean ni une dépendance injectée.

Un service est souvent transactionnel, mais **la transaction n'est pas
systématique**. Déterminer son besoin opération par opération : invariants à
préserver, lectures nécessaires, écritures atomiques et gestion des erreurs.
Une annotation de classe peut convenir si toutes les opérations partagent
réellement la même règle ; ne pas l'ajouter par réflexe.

Pour les opérations transactionnelles, appeler le service via son bean Spring.
Un appel interne `this` ne crée pas une nouvelle interception transactionnelle.
Définir les règles de rollback selon les erreurs du cas d'usage ; l'annotation
readOnly est une indication transactionnelle, pas une autorisation métier ni
une garantie générale d'interdiction des écritures.

Si deux services doivent réussir ou échouer ensemble, placer l'orchestration
dans un service intermédiaire qui ouvre ou rejoint la transaction, puis appelle
les deux services proxifiés. Les conditions de partage de REQUIRED sont
décrites dans [ApiService facultatif](jvm-stereotypes.md#apiservice-facultatif--mesurer-le-besoin).
Ne pas déplacer cette orchestration dans le contrôleur. Si le service métier
existant couvre déjà l'opération et sa transaction, l'appeler directement.

Deux formes sont autorisées, à choisir selon le besoin de contrat :

- Une interface FooService et sa classe FooServiceImpl implémentant le contrat.
- Une classe concrète FooService seule, sans interface ni fichier Impl.

Ces formes respectent les frontières de packages. Une implémentation cachée
dans impl et consommée de l'extérieur expose une interface hors impl. Un service
public concret ne peut pas importer son repository d'écriture interne. Le CRUD
fourni utilise donc le couple interface/implémentation ; le choix n'est pas une
obligation générale pour tous les services.

Le suffixe Impl est facultatif ; ne pas produire les deux organisations à la
fois. Le service métier reste FooService même lorsqu'un FooApiController
l'appelle. Un FooApiService n'est créé que pour une responsabilité propre à la
frontière API qui le nécessite.

Référence : [transactions déclaratives et limites des proxys Spring](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html).

## Converter : correspondance des propriétés, sans métier

Un convertisseur copie les propriétés d'un objet vers un autre, comme le ferait
un outil de mapping. La mention de Dozer illustre uniquement cette fonction :
elle ne prescrit ni l'ajout de Dozer ni une autre bibliothèque.

Il ne vérifie pas les droits, ne consulte pas un repository ou un service, ne
résout pas un tenant et ne crée pas de valeur par défaut métier. Les décisions
de normalisation, calcul, recherche de relation et validation sont prises en
amont par le service. Une composition de mappings reste mécanique.

**Un Converter n'est jamais une classe injectée**, en Java comme en Kotlin :
pas de Component, Service, méthode Bean ni injection par constructeur, champ ou
setter dans ses utilisateurs. Cette règle n'impose pas des méthodes statiques
et ne change pas son stéréotype en Utils.

Pour une mise à jour, charger l'entité existante dans le service puis copier
uniquement les propriétés modifiables via le convertisseur. Conserver les
identifiants, versions de verrouillage optimiste et relations non concernées.
Ne pas remplacer aveuglément l'entité chargée par une nouvelle entité reconstruite
depuis la requête. Documenter le périmètre du mapping ; la décision d'autoriser
la modification d'un champ appartient toujours au service.

## Exemple CRUD corrigé, dans les deux langages

Les [modèles du skill](../../../.agents/skills/jvm-services/SKILL.md#modèles-java-et-kotlin)
fournissent un parcours complet : Controller → Service → Repository, avec
Resource, Entity, Converter, exception métier et ExceptionHandler séparés.
Chaque type public est fourni dans son propre fichier.

L'exemple concerne **le front de l'application**. Foo possède son propre cycle
de vie, un identifiant Long généré et un libellé label. `FooController` reçoit
les `FooResource` et délègue à `FooService`. La documentation de ces routes
par Swagger ou ReDoc ne change aucun de ces noms.

Pour une intégration partenaire explicite, le point d'entrée serait
`FooApiController` sur `/api/v1/exposed/foos`, avec `FooApiResource`.
Conserver `FooService`, `FooEntity`, `FooConverter` et les repositories du
moteur. Évaluer séparément le besoin d'un `FooApiService`.
Vérifier aussi les [réponses d'erreur](jvm-exceptions.md). Le modèle
`FooExceptionHandler` cible uniquement `FooController`. Si le partenaire doit
recevoir un 404 en cas de `FooNotFoundException`, prévoir ce traitement pour
`FooApiController` avec son contrat `ErrorApiDto`. Tester les deux routes pour
éviter qu'un handler global transforme cette absence en 400.

Remplacer __PACKAGE__ par le domaine public sous com.calinfo.nomapplication.
FooService, FooEntity et FooReadRepository sont hors impl. FooServiceImpl,
FooWriteRepository, FooConverter et FooExceptionHandler sont dans
`__PACKAGE__.impl`. L'adaptateur `OffsetPageable` y reste un détail du service.
Toute méthode paginée d'un repository Spring Data accepte `Pageable`.
`DynamicListDto` rejoint les marqueurs dans le package commun
`__MARKER_PACKAGE__`. Le contrôleur injecte FooService. L'implémentation lit
par FooReadRepository et écrit par FooWriteRepository, sans rendre ce dernier
accessible par une dépendance depuis le domaine public.

Sur `FooController`, `@RequestMapping("/api/v1/foos")` porte toute la racine.
Les annotations des méthodes sont les mêmes en Java et en Kotlin.

| Opération | Mapping de méthode | Délégation |
| --- | --- | --- |
| create | `@PostMapping` avec un FooResource typé | fooService.create(resource) |
| list | `@GetMapping` avec start et limit typés | fooService.list(start, limit), retour DynamicListDto |
| read | `@GetMapping("/{id}")` avec un Long lié au chemin | fooService.read(id) |
| update | `@PutMapping("/{id}")` avec un FooResource typé | fooService.update(id, resource) |
| delete | `@DeleteMapping("/{id}")` | fooService.delete(id), puis statut 204 |

L'exemple retourne 201 avec Location et la ressource créée pour create,
200 pour read/list/update et 204 sans corps pour delete. Les routes sont
versionnées, en minuscules.
Les contrôleurs adaptent ces métadonnées HTTP sans prendre de décision métier.

Les politiques suivantes servent uniquement à rendre l'exemple cohérent et
vérifiable ; elles ne deviennent pas des règles universelles du domaine :

- create refuse un id fourni par le client, puis laisse le stockage le générer.
- label doit être présent et non blanc, sans normalisation implicite.
- update charge l'existant ; si le corps porte un id, il doit égaler celui du
  chemin. Le chemin fait autorité et le convertisseur ne réécrit pas l'id.
- Une ressource absente produit FooNotFoundException, traduite en 404 ; une
  entrée métier invalide produit FooValidationException, traduite en 400.
  Ces deux types dérivent de BusinessException avec des codes traduisibles.
- create/update/delete portent une transaction REQUIRED et read une transaction
  readOnly, à titre d'exemple JPA. Les services d'un autre cas d'usage peuvent
  avoir d'autres besoins ou ne pas être transactionnels.
- list retourne DynamicListDto avec les éléments du lot et le total avant
  pagination. Le modèle readOnly utilise un décalage start exact, un limit borné
  et un tri stable défini par `findAllByOrderByIdAsc`. Les valeurs 0/50/200 sont
  illustratives. Avec les seules bornes validées, le service construit un
  `OffsetPageable` sans tri. Il ne relaie jamais un `Pageable` fourni par HTTP.
  Si des filtres sont proposés, choisir une méthode explicite pour chaque cas
  et lui transmettre les valeurs. Les mêmes critères s'appliquent à la liste
  et au comptage.

Le handler Foo précise le 404, avec priorité sur le handler commun. Les autres
exceptions métier sont traduites par la frontière globale ; le service ne capture
pas l'erreur pour la journaliser. Fusionner les messages foo.* des modèles avec
les catalogues communs error.*. Le corps ErrorDto contient code et arguments
publics, pour traduction cliente, sans message humain par défaut ni cause technique. Ne pas traiter globalement toute erreur de
programmation comme une erreur client.
La convention Resource et ses marqueurs sont fournis par le pattern des
stéréotypes ; Java utilise Getter/Setter Lombok sans Data, Kotlin ses propriétés.

Les modèles corrigent les fautes de l'exemple manuscrit : corps de méthode
valide, variable resource transmise, implements/override corrects, constructeur
cohérent, champs typés et Resource générique. Ils montrent une interface publique
et son implémentation interne. Ne pas supprimer ici l'interface en déplaçant le
service hors impl : sa dépendance au repository d'écriture deviendrait interdite.
En Kotlin, conserver les open nécessaires aux transactions ; internal ne remplace
pas la frontière architecturale de packages.

En base relationnelle, privilégier Spring Data JPA. Les [repositories](jvm-repositories.md)
de Foo manipulent `FooEntity`. Une lecture filtrée s'exprime d'abord par une
méthode dérivée et retourne normalement des entités complètes. Le service
utilise `FooConverter` pour produire les ressources du front. Pour une écriture,
convertir le résultat de `save`, qui peut être distinct de l'instance fournie.
Référence : [persistance et comportement de save dans Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/jpa/entity-persistence.html).

## Homogénéité des noms et des URL

Avant de choisir un nom, examiner les opérations et routes comparables du
projet. Garder un vocabulaire anglais cohérent à travers contrôleurs, contrats,
services, implémentations et autres appelants, dans les deux langages.

- Les opérations applicatives CRUD suivent **create, read, update, delete**.
  Ne pas nommer la même suppression delete dans un service et remove dans un
  autre, ni changer de verbe entre contrôleur et service pour la même opération.
- Les signatures imposées par une bibliothèque restent intactes : save,
  findById et delete de Spring Data ne sont pas renommées pour satisfaire le
  vocabulaire des opérations applicatives. Les opérations métier plus précises
  conservent leur sens : une annulation n'est pas automatiquement un delete.
- Pour l'initialisation, employer init ou init suivi de l'objet selon le
  vocabulaire déjà retenu, puis conserver ce choix. Ne pas alterner init,
  initialize et setup pour le même rôle. En Kotlin, distinguer une fonction
  initFoo()/init() d'un bloc d'initialisation `init { ... }`.
- Les URL suivent la même cohérence sémantique : si l'objet courant est
  `/users/current`, garder `/foos/current` pour un besoin équivalent, sans
  alterner current, me ou self. Ne pas créer une route current sans besoin.

Cette règle concerne aussi les autres familles d'opérations, pas seulement les
quatre méthodes CRUD. Préserver les contrats déjà publiés : un écart existant
ne justifie pas une rupture de compatibilité ou un renommage général hors
périmètre. Pour une nouvelle famille, retenir la convention du projet ; faire
converger un ancien contrat nécessite un changement explicite et compatible.

Les opérations list de contrôleur/service sont toujours paginées et retournent
DynamicListDto plutôt qu'une collection nue. Appliquer le
[contrat HTTP et pagination](jvm-rest-api.md), y compris pour les sous-composantes
et les relations filtrées. Le nom de cette enveloppe générique commune est
conservé explicitement ; les Resource/Dto métier contenus suivent la frontière Api.

## Vérifier le changement

Vérifier les frontières réelles : un contrôleur appelant uniquement le service
approprié, des entrées désérialisées en types métier de transfert, des conversions
sans bean ni métier et des transactions seulement aux endroits utiles.
Compiler dans le langage du module et tester les comportements concernés :
liaison HTTP, délégation, résultat CRUD, erreurs et invariants de mise à jour.
Pour une orchestration transactionnelle, vérifier le rollback commun sur erreur.
Suivre aussi les [adaptations Kotlin/Spring](../kotlin-spring.md), notamment
les proxys, le constructeur JPA et la désérialisation des objets Kotlin.
