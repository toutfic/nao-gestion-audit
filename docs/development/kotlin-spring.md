# Adapter les patterns à Java ou Kotlin

## Choisir la langue du module

Les patterns de stéréotypes, services/CRUD, scheduler et asynchrone définissent
les mêmes règles pour Java et Kotlin avec Spring. Identifier le langage du
module avant de développer : écrire
le nouveau code en Java dans un module Java et en Kotlin dans un module Kotlin.
Dans un projet mixte, suivre la langue du composant et les conventions du dépôt.

Les identifiants java-scheduler et java-async restent inchangés pour préserver
les liens existants. Leurs descriptions et leurs ressources couvrent les deux
langages. Les fichiers .java.template et .kt.template sont des variantes :
choisir celle du module, sans créer deux classes de même nom JVM.

Avant d'écrire un type, appliquer les
[stéréotypes et règles de nommage](patterns/jvm-stereotypes.md). Les DTO Kotlin
utilisent leurs accesseurs natifs. Une interface Resource Kotlin
expose var id ; une classe Kotlin implémentant un contrat Resource Java existant
emploie les accesseurs explicites du
[modèle d'interopérabilité](../../.agents/skills/jvm-stereotypes/assets/ExampleResourceInterop.kt.template).
Pour les utilitaires, constantes et builders, adapter les formes statiques aux
objects/companion objects et au contrat d'accès JVM attendu.
Le suffixe Impl est également autorisé en Kotlin pour la classe qui implémente
une interface, par exemple FooServiceImpl : FooService ou FooBuilderImpl :
FooBuilder. Il suit le stéréotype et ne rend pas obligatoire un couple de types :
FooService peut rester une classe concrète unique si les frontières impl sont respectées.

## Domaines et visibilité Kotlin

Appliquer le [pattern des packages](patterns/jvm-packages.md) : tous les domaines
métier et techniques sont sous com.calinfo.nomapplication, récursifs à tout
niveau. Un domaine expose ses contrats et cache ses détails dans impl ; réduire
les dépendances entre domaines pour permettre une compréhension locale.
Les noms et déclarations de packages sont anglais et en minuscules, comme en Java.

internal limite l'accès au module de compilation et n'isole pas un sous-package.
private au niveau du fichier ne remplace pas non plus cette frontière. Les
imports, signatures, types génériques et paramètres d'injection respectent impl,
même lorsque les types sont public pour permettre les proxys ou l'assemblage.
Les entités et repositories de lecture restent hors impl ; les repositories
d'écriture et les services concrets cachés sont dans le même périmètre interne.

## Modèles Kotlin disponibles

| Responsabilité | Modèle |
| --- | --- |
| Fermeture propriétaire et emprunt d'un flux | [StreamWriterHelper](../../.agents/skills/jvm-resources/assets/StreamWriterHelper.kt.template) et [StreamOpener](../../.agents/skills/jvm-resources/assets/StreamOpener.kt.template) |
| Événement dédié et méthode onFooEvent | [Modèles événements Kotlin](../../.agents/skills/jvm-events/SKILL.md) |
| Traduction backend optionnelle avec locale du destinataire | [UserMessageService](../../.agents/skills/jvm-i18n/assets/UserMessageService.kt.template) |
| Contrôleur, service, ressource, entité, repository et conversion CRUD | [Modèles Kotlin du skill jvm-services](../../.agents/skills/jvm-services/SKILL.md#modèles-java-et-kotlin) |
| Enveloppe data/count et décalage start exact | [DynamicListDto](../../.agents/skills/jvm-services/assets/DynamicListDto.kt.template) et [OffsetPageable](../../.agents/skills/jvm-services/assets/OffsetPageable.kt.template) |
| Scheduler avec les trois annotations, logs corrélés et garde hors transaction | [Scheduler.kt.template](../../.agents/skills/java-scheduler/assets/Scheduler.kt.template) |
| Listener appelant le point d'entrée Scheduled du bean injecté | [HealthcheckListener.kt.template](../../.agents/skills/java-scheduler/assets/HealthcheckListener.kt.template) |
| Constantes communes au verrou, au healthcheck et à la relance | [HealthcheckValue.kt.template](../../.agents/skills/java-scheduler/assets/HealthcheckValue.kt.template) |
| Service intermédiaire portant la transaction métier | [TransactionalService.kt.template](../../.agents/skills/java-scheduler/assets/TransactionalService.kt.template) |
| Point d'entrée Async retournant Future<Boolean> | [AsyncService.kt.template](../../.agents/skills/java-async/assets/AsyncService.kt.template) |
| Exécuteur Async configurable et nommé taskExecutor | [AsyncConfiguration.kt.template](../../.agents/skills/java-async/assets/AsyncConfiguration.kt.template) |

## Contrats conservés

- **Scheduler** : fonction publique sans argument retournant Unit, avec
  HealthcheckScheduler, SchedulerLock et Scheduled sur la même fonction. Le
  listener appelle cette fonction sur le bean injecté. L'exécution demeure
  synchrone sous le verrou ; les règles de validité du verrou sont inchangées.
- **Traces** : premier appel `log.info` pour le début, dernier `log.info`
  dans finally pour la fin, avec le même identifiant unique par invocation.
- **Transactions** : aucun scheduler transactionnel, y compris par héritage ou
  par son appelant. Le service intermédiaire injecté porte les transactions
  métier nécessaires. Le garde Spring de transaction est identique.
- **Asynchrone** : annotation Async et fonction publique onXXX dont le retour
  reste Future<Boolean>. CompletableFuture.completedFuture(result) transmet
  le résultat du corps au proxy. Le passage à Kotlin conserve ce contrat ;
  les modèles n'introduisent pas une fonction suspend ni un retour Deferred.
- **Pools** : ThreadPoolTaskScheduler pour les schedulers ; ThreadPoolTaskExecutor
  dans la compétence asynchrone. Les réglages restent à la charge du développeur.
- **Contrôleur/service** : entrées Resource/Dto typées, contrôleur sans métier,
  transaction ou repository ; service portant les règles et ses transactions
  utiles. Les Converter sont des classes ordinaires instanciées directement,
  sans injection ni intelligence métier. Les noms des opérations applicatives
  et les URL restent homogènes selon le [pattern services/CRUD](patterns/jvm-services.md).

## Adaptations du langage

Les classes et fonctions Kotlin sont finales par défaut. Les modèles déclarent
explicitement open les classes et fonctions interceptées par Spring/ShedLock,
afin de fonctionner sans imposer un plugin au build cible. Si kotlin-spring est
déjà utilisé, conserver sa configuration et vérifier que les annotations du
composant sont bien couvertes. Les méthodes de bean restent publiques ; éviter
internal pour un nom JVM auquel la configuration Spring doit se référer.

La configuration Kotlin emploie Configuration(proxyBeanMethods = false) : elle
n'a pas besoin de sous-classe pour intercepter des appels entre méthodes Bean.
Les composants injectables reçoivent leurs dépendances par constructeur dans
des propriétés private val. Cette règle ne rend pas injectable un Converter.
Les classes qui journalisent suivent les règles de génération ci-dessous.

Échapper le dollar des expressions Spring dans les chaînes Kotlin ordinaires :
utiliser par exemple `@Value("\${devops.async.core-pool-size:2}")`. Sans cet
échappement, Kotlin essaierait d'interpréter l'expression avant Spring. Les
identifiants utilisés dans les annotations sont des const val dans l'object
HealthcheckValue, afin de rester des constantes de compilation.

## Loggers Java et Kotlin

Sur chaque classe qui écrit une trace, placer `@Slf4j` au niveau de la classe.
Importer `lombok.extern.slf4j.Slf4j` et utiliser le membre `log` généré par
Lombok. Ne déclarer ni champ statique, ni propriété d'instance, ni logger
dans un `companion object`. Le nom du logger identifie la classe annotée.
Les [règles sur les exceptions](patterns/jvm-exceptions.md) restent applicables
aux handlers partagés, en particulier la conservation de l'origine.

- **Java** — inclure Lombok à la compilation et activer son processeur
  d'annotations pour les sources concernées, tests compris. Voir la
  [documentation de Lombok](https://projectlombok.org/features/log).
- **Kotlin** — employer une version du [plugin Lombok du compilateur Kotlin](https://kotlinlang.org/docs/lombok.html#loggers)
  qui génère `log` sur les classes Kotlin, avec la même version que le
  compilateur. Configurer `org.jetbrains.kotlin.plugin.lombok` sous Gradle,
  ou `kotlin-maven-lombok` et le plugin de compilation `lombok` sous Maven.
  La dépendance Java seule ne suffit pas. Les DTO Kotlin conservent leurs
  propriétés natives pour leurs accesseurs.
  Les modèles ont été compilés avec Kotlin et son plugin Lombok en version
  2.5.0. Le compilateur signale que ce plugin est expérimental. Lors du test
  en 2.2.21, l'annotation sur une classe Kotlin ne générait pas `log`.
  Vérifier cette capacité dans le module cible avant de reprendre les modèles.
- **Vérification** — compiler les classes annotées et contrôler la catégorie
  des traces. Si `log` ne se résout pas, vérifier le plugin, les versions et
  les réglages de `lombok.config` avant l'intégration. Ne pas contourner le
  problème en réintroduisant un logger manuel.

## CRUD et persistance Kotlin

Appliquer le [contrat URL et pagination](patterns/jvm-rest-api.md) dans les deux
langages. Les routes sont versionnées, en minuscules avec des tirets. Chaque
nom de ressource reste au pluriel, même pour un seul objet. Utiliser les verbes
et statuts adaptés et passer par le parent pour les composantes. La pagination
conserve start comme décalage exact.
DynamicListDto utilise R : Serializable, des propriétés natives et un count Long
pour le total filtré. Les noms de paramètres HTTP avec tirets sont liés
explicitement aux variables Kotlin, par exemple RequestParam("contact-id")
vers contactId ; ne pas transposer le camelCase dans l'URL.

Les modèles de service utilisent des classes et fonctions open pour les
transactions, même en l'absence de kotlin-spring. Le contrat d'interface reste
facultatif si les frontières le permettent. Dans le CRUD fourni, FooService reste
une interface publique et FooServiceImpl est dans impl avec FooWriteRepository ;
FooReadRepository et FooEntity restent hors impl. Une classe publique seule ne
peut pas importer le repository caché. La construction `FooConverter()` reste locale au service ; une
propriété private val contenant ce convertisseur n'en fait pas une injection.

Les Resource/Dto Kotlin utilisent leurs propriétés et accesseurs natifs.
Vérifier la désérialisation avec la configuration JSON du projet, notamment le
module Jackson Kotlin lorsqu'il est utilisé. Le modèle de ressource fournit des
valeurs null par défaut pour les champs encore absents ; le service porte les
validations illustrées, sans inventer un id avant la création.

Pour l'exemple JPA, FooEntity est une classe ordinaire open avec un constructeur
sans argument et des propriétés open. Les annotations @field:Id et @field:Column
choisissent l'accès aux champs. Cette forme ne demande pas de plugin JPA pour
compiler le modèle. Si le projet utilise déjà des plugins Kotlin JPA/no-arg ou
all-open, conserver leur configuration compatible avec sa version. Ne pas
transformer automatiquement une entité en data class : égalité, hashCode et
toString doivent respecter son identité et ses éventuelles relations.

Références : [Spring et les classes Kotlin persistées](https://docs.spring.io/spring-framework/reference/languages/kotlin/spring-projects-in.html)
et [constructeurs no-arg Kotlin pour les frameworks](https://kotlinlang.org/docs/no-arg-plugin.html).

## Exceptions Kotlin et frontières de traitement

Le [pattern des exceptions](patterns/jvm-exceptions.md) s'applique à l'identique
au métier, à HTTP et aux tâches de fond. Les quatre bases Kotlin sont open et
dérivent de RuntimeException ; leurs sous-types se créent selon le besoin du
domaine. Les paramètres de messages sont des Array<out Any?> copiés ; les
messages utilisateur sont traduits par le client à partir du code et des arguments.
Le [pattern i18n](patterns/jvm-i18n.md) réserve la traduction backend aux canaux
sans front avec une locale explicite, pas à un contexte HTTP implicite.

ErrorException conserve la cause d'une branche supposée impossible sans arrêter
l'application. L'absence de checked exceptions imposées par Kotlin ne change pas
le comportement de rollback des types JVM. Les captures restent ciblées et un
catch ne rétablit pas une transaction rollback-only.

Les modèles Async injectent BackgroundExecutionService et fournissent un Callable
au traitement central sur le thread worker. Le Future conserve l'échec après son
log ERROR. Le pool des schedulers reçoit le ErrorHandler central ; aucune méthode
de traitement n'est entourée d'un catch uniquement pour journaliser.

## Raccorder le healthcheck embarqué

Le kit healthcheck contient l'implémentation complète de référence en Java/JVM ;
il ne dépend d'aucune bibliothèque applicative privée. Une infrastructure JVM
compatible déjà présente peut être utilisée depuis Kotlin. Les modèles Kotlin
emploient cette interopérabilité : event.eventName appelle le getter Java et
SchedulerExecutionTrace expose ses méthodes statiques.

Dans un module entièrement Kotlin où l'infrastructure doit être installée,
**adapter les sources complètes fournies en Kotlin**, sous com.calinfo.nomapplication,
au lieu d'imposer l'ajout de code métier Java ou de chercher un autre dépôt.
Le namespace du banc n'est pas celui de la nouvelle intégration. Suivre la
[carte de placement](../../.agents/skills/java-scheduler/references/first-scheduler.md#carte-de-placement-dans-le-projet-cible)
pour les contrats publics, les détails impl et leur assemblage découvert par scan.
Le [plan du code healthcheck](../../.agents/skills/java-scheduler/references/implementation.md)
énumère les composants et leurs responsabilités. Conserver ces points lors du portage :

| Composant | Adaptation et invariant |
| --- | --- |
| Annotation | annotation class ciblant les fonctions, rétention RUNTIME et propriété value de type String. |
| Aspect et configuration | Fonctions proxifiables, ordre ShedLock avant supervision, activation conditionnelle et même choix de DataSource. |
| Propriétés | Classe ordinaire avec propriétés configurables ; ne pas générer un toString de data class qui exposerait la clé. |
| Registre et interfaces | Conserver les signatures d'une interface JVM déjà intégrée, notamment Optional<String> ; ne pas remplacer isolément un retour par String?. |
| DTO et client HTTP | Conserver les noms JSON, la gestion des réponses nulles, les délais et l'absence de données sensibles dans les erreurs. |
| Manager, contrôleur et événement | Même catalogue, même mapping durable, même URL, mêmes droits et publication de l'événement vers le listener. |
| Trace d'exécution | Conserver un contexte par thread, un identifiant par invocation, la restauration imbriquée et le nettoyage en finally. |

Les six modèles Kotlin de scheduler et d'asynchrone ne constituent pas une seconde copie déjà portée de
toute l'infrastructure : cette adaptation appartient à l'intégration dans le
projet cible. Réutiliser un composant existant évite une conversion générale
sans rapport avec la demande. Garder les attributions du code adapté.

Compiler et tester dans le build Kotlin du projet. Vérifier réellement les
proxys, le verrou depuis la relance, les logs sur erreur, les transactions dans
le service, et le Future rendu sur le bon exécuteur. Les propriétés, les noms de
verrou, les tables et les variables d'environnement sont communs aux langages.

Références : [Spring avec Kotlin](https://docs.spring.io/spring-framework/reference/languages/kotlin/spring-projects-in.html),
[plugin Kotlin all-open](https://kotlinlang.org/docs/all-open-plugin.html) et
[interopérabilité Java/Kotlin](https://kotlinlang.org/docs/java-interop.html).
