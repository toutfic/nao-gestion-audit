---
name: jvm-exceptions
description: >-
  Créer ou modifier des exceptions Java/Kotlin, leurs handlers centralisés,
  codes métier traduisibles et logs DEBUG/WARN/ERROR, traiter un échec HTTP,
  scheduler ou Async, ou concevoir une récupération avec transactions et rollback.
---

# Exceptions et prise en charge Java/Kotlin

Lire le [pattern commun](../../../docs/development/patterns/jvm-exceptions.md)
et appliquer les [frontières de packages](../../../docs/development/patterns/jvm-packages.md).
La politique couvre HTTP et les tâches de fond ; elle ne demande pas un catch
dans chaque méthode pour logger.

## Choisir le traitement

1. Identifier le contexte et la frontière responsable : handler HTTP, sécurité,
   ErrorHandler de scheduler ou exécution Async centrale. Réutiliser la gestion
   existante et vérifier le chemin effectif de l'erreur avant d'ajouter un advice.
2. Classifier toute nouvelle exception personnalisée dans l'une des quatre bases
   RuntimeException : BusinessException, TechnicalException, ErrorException ou
   ApplicationSecurityException. Sous-classer selon le besoin du domaine ; ne pas
   créer une cinquième famille indépendante. ErrorException signifie branche
   supposée impossible, sans arrêt automatique de l'application.
3. Pour métier/sécurité, définir code stable et paramètres traduisibles, puis
   conserver les causes utiles. Les services ne fabriquent pas de phrase dans
   une langue fixe. Le handler transmet code et arguments pour traduction cliente,
   sans message humain par défaut ni Throwable technique. Lire le
   [pattern i18n](../../../docs/development/patterns/jvm-i18n.md) pour un canal sans front.
4. Laisser remonter. Réserver la capture locale à une alternative réelle ou à
   une traduction nécessaire du contrat ; ne pas logger et relancer à chaque
   couche. DEBUG avec exception pour la prise en charge normale ; récupération
   DEBUG avec exception + WARN message seul ; ERROR avec exception sans DEBUG.
5. Conserver le rollback par défaut lorsque l'exception Runtime remonte.
   Vérifier l'alternative localement traitée : elle ne répare pas une transaction
   déjà rollback-only et ne justifie pas un noRollbackFor général.

## Modèles

Les fichiers .java.template et .kt.template sont les deux variantes du même
contrat. __EXCEPTION_PACKAGE__ désigne un domaine public tel que
com.calinfo.myapp.common.exception ; son .impl contient les détails découverts
par Spring. __MARKER_PACKAGE__ désigne les marqueurs Dto/Resource déjà intégrés.

| Rôle | Java | Kotlin |
| --- | --- | --- |
| Base métier extensible | [BusinessException](assets/BusinessException.java.template) | [BusinessException](assets/BusinessException.kt.template) |
| Base technique extensible | [TechnicalException](assets/TechnicalException.java.template) | [TechnicalException](assets/TechnicalException.kt.template) |
| Branche supposée impossible | [ErrorException](assets/ErrorException.java.template) | [ErrorException](assets/ErrorException.kt.template) |
| Base sécurité applicative | [ApplicationSecurityException](assets/ApplicationSecurityException.java.template) | [ApplicationSecurityException](assets/ApplicationSecurityException.kt.template) |
| Contrat de journalisation | [ExceptionLogService](assets/ExceptionLogService.java.template) | [ExceptionLogService](assets/ExceptionLogService.kt.template) |
| Trois formes de logs centralisées | [ExceptionLogServiceImpl](assets/ExceptionLogServiceImpl.java.template) | [ExceptionLogServiceImpl](assets/ExceptionLogServiceImpl.kt.template) |
| Réponse utilisateur code/arguments | [ErrorApiDto](assets/ErrorApiDto.java.template) | [ErrorApiDto](assets/ErrorApiDto.kt.template) |
| Frontière HTTP partagée | [GlobalExceptionHandler](assets/GlobalExceptionHandler.java.template) | [GlobalExceptionHandler](assets/GlobalExceptionHandler.kt.template) |
| Contrat d'exécution de fond | [BackgroundExecutionService](assets/BackgroundExecutionService.java.template) | [BackgroundExecutionService](assets/BackgroundExecutionService.kt.template) |
| Traitement synchrone dans le worker Async | [BackgroundExecutionServiceImpl](assets/BackgroundExecutionServiceImpl.java.template) | [BackgroundExecutionServiceImpl](assets/BackgroundExecutionServiceImpl.kt.template) |
| ErrorHandler Spring du scheduler | [SchedulerErrorHandler](assets/SchedulerErrorHandler.java.template) | [SchedulerErrorHandler](assets/SchedulerErrorHandler.kt.template) |

Adapter les catalogues [anglais](assets/messages/messages.properties),
[français](assets/messages/messages_fr.properties) et
[espagnol](assets/messages/messages_es.properties) au moteur du client, en
conservant leurs codes et paramètres. Le [CRUD](../jvm-services/SKILL.md)
fournit ses codes de domaine. Ne pas installer ces fichiers comme traduction
HTTP serveur par défaut ; le client résout la langue et le repli.
La [configuration MessageSource](assets/examples/application-example.yml) et
les modèles du [skill i18n](../jvm-i18n/SKILL.md) ne sont utiles que si un canal
sans front exige une traduction backend à locale explicite.

Conserver les statuts spécifiques et la priorité des handlers de domaine avant
le fallback HTTP global. Le modèle sécurité 403 s'adapte aux points de traitement
existants pour l'authentification et les réponses 401 ; il ne remplace pas la sécurité.

Raccorder le SchedulerErrorHandler au pool via l'interface ErrorHandler et le
qualificatif schedulerErrorHandler. Les [modèles Async](../java-async/SKILL.md)
emploient BackgroundExecutionService sur le thread worker afin de tracer l'échec
avant son stockage dans le Future, sans catch local ni retour false de secours.

## Vérifier

Documenter en français les cas d'erreur, causes, codes et alternatives. Vérifier
logs, codes/arguments stables, statuts et absence de données techniques dans les réponses,
les échecs de fond et les transactions. Préserver les diagnostics expurgés des
clients dont les erreurs contiennent des secrets. Ne pas annoncer l'absence
d'erreur silencieuse sur la seule présence d'un ControllerAdvice.
