---
name: jvm-i18n
description: >-
  Développer une application multilingue Java/Kotlin, transmettre des codes et
  paramètres au client, adapter les catalogues ou traduire un courriel/document
  côté serveur avec une locale explicite. À utiliser pour choisir où traduire
  un contenu et maintenir cette frontière dans les contrats API.
---

# Application multilingue Java/Kotlin

Lire le [pattern commun](../../../docs/development/patterns/jvm-i18n.md), référence
du contrat code + paramètres et du choix entre traduction cliente et serveur.
Respecter les [packages](../../../docs/development/patterns/jvm-packages.md) et
les stéréotypes du projet pour les types ajoutés.

## Choisir le chemin utile

1. Identifier le destinataire du contenu. L'application reste multilingue : le
   client traduit ce qu'il affiche ; un courriel ou document sans rendu client
   peut nécessiter une traduction serveur.
2. Pour le client, réutiliser ses codes, catalogues et moteur i18n. Le serveur
   envoie le code stable et les paramètres publics, sans message humain par défaut.
   Préserver le type, la position et la signification des paramètres ; ne pas
   concaténer des fragments traduits dans le serveur.
3. Pour le front interne, transmettre code et arguments via `ErrorDto`.
   Réserver `ErrorApiDto` aux routes avec le segment `/exposed/` publiées
   pour des applications tierces hors de notre maîtrise. Les modèles
   [Java](../jvm-exceptions/assets/ErrorDto.java.template) et
   [Kotlin](../jvm-exceptions/assets/ErrorDto.kt.template) copient les conteneurs
   et neutralisent les objets non admissibles en null à leur position. Fournir
   dès le producteur des valeurs publiques : cette défense ne détecte pas les
   secrets déjà présents dans des String. Aucun Throwable ou Entity ne sort.
4. Adapter les exemples de catalogues
   [exceptions](../jvm-exceptions/assets/messages/messages.properties) et
   [services](../jvm-services/assets/messages/messages.properties) au format du
   client, en conservant codes et paramètres. Ne pas les installer comme une
   traduction HTTP serveur automatique.

## Canal réellement traduit côté serveur

Seulement pour un courriel, document ou autre canal qui en a besoin, réutiliser
le service de traduction existant ou adapter ces variantes :

| Responsabilité | Java | Kotlin |
| --- | --- | --- |
| Contrat public de rendu avec locale explicite | [UserMessageService](assets/UserMessageService.java.template) | [UserMessageService](assets/UserMessageService.kt.template) |
| Résolution MessageSource interne | [UserMessageServiceImpl](assets/UserMessageServiceImpl.java.template) | [UserMessageServiceImpl](assets/UserMessageServiceImpl.kt.template) |

Remplacer __I18N_PACKAGE__ par le domaine public sous com.calinfo.nomapplication ;
l'implémentation demeure dans son impl et les consommateurs injectent l'interface.
Le modèle resolve(code, arguments, recipientLocale) ne lit aucun contexte HTTP.
Fournir la langue du destinataire explicitement et définir le repli ; le modèle
choisit l'anglais. Les
[catalogues backend optionnels](assets/messages/user-messages.properties)
illustrent un objet de courriel. Si MessageSource est retenu, désactiver son repli
vers la locale système et charger le catalogue anglais de base, selon la fiche.
Ne pas ajouter cette configuration à une application qui ne traduit que côté client.

## Vérifier

Vérifier l'absence de message dans les erreurs client et la stabilité de code et
arguments quand la locale HTTP change. Vérifier copies et neutralisation des
paramètres non publics sans convertir arbitrairement un objet en texte.
Pour un rendu serveur, vérifier fr/en/es selon les langues réellement retenues,
le code absent et le repli avec une langue JVM différente. Préserver les règles
de logs, sécurité, statuts et transactions des patterns existants.
