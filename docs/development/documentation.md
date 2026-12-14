# Documentation du code et intentions

## Documenter pour permettre une reprise autonome

Tout code créé ou modifié est documenté en français, selon le style du dépôt.
Conserver près du code les explications durables données pendant la demande :
pourquoi le besoin existe, les responsabilités, règles métier et décisions utiles.
Les noms de classes/méthodes et la documentation doivent permettre à un humain
ou une IA de reprendre le sujet plusieurs mois après sans relire le chat.

Expliquer l'intention et les raisons, au-delà du comportement visible. Décrire
les invariants non évidents concernés : transactions, droits, concurrence,
propriété/fermeture des ressources, dates et fuseaux, compatibilité, pagination,
performances, langues et erreurs. Documenter les alternatives écartées seulement
si cette raison aide à comprendre le choix final.

Ne pas commenter pour remplir : éviter la paraphrase des lignes évidentes,
les notes temporaires et la copie intégrale d'une conversation. Une justification
doit décrire le comportement final et ses limites réelles, sans présenter une
intention non implémentée comme une garantie acquise.

## Placer et maintenir les explications

Utiliser Javadoc en Java, KDoc en Kotlin et le format natif des fichiers concernés.
Les commentaires ciblés expliquent les décisions locales. Les migrations et
les tests documentent aussi le pourquoi du changement et du scénario vérifié.
Pour un format sans commentaires comme JSON, utiliser la documentation technique
associée sans introduire une syntaxe invalide.

À chaque modification, relire la documentation existante autour du code touché.
Mettre à jour ou supprimer tout commentaire devenu faux ou obsolète. La même
obligation concerne les fiches de référence, exemples et configurations touchés.

## Référencer les impacts des deux côtés

Si la modification d'un élément impose une contrainte ou un changement dans un
autre, documenter ce lien **sur chacun des éléments concernés**, à l'endroit où
il est utile. Cela peut concerner une classe, une méthode, une annotation, une
propriété, un contrat d'événement ou une configuration.

Par exemple, un événement et son listener documentent leur contrat et leur lien ;
un paramètre consommé par un scheduler et sa configuration précisent ensemble
l'effet attendu. Une IA lisant un seul de ces éléments doit pouvoir identifier
l'autre élément à examiner avant de modifier ce contrat.

Utiliser des références précises et maintenues, sans dupliquer de longs blocs
qui risqueraient de diverger. Le lien bidirectionnel concerne les dépendances
importantes pour la compréhension ou l'évolution, pas chaque import banal.
Ne pas créer une dépendance de production vers impl pour écrire une référence
documentaire ; les [frontières de packages](patterns/jvm-packages.md) restent applicables.

## Relecture avant de terminer

Vérifier que la documentation explique le résultat livré, ses intentions et les
impacts pertinents. Relire aussi les éléments liés, même s'ils ont été trouvés
par une référence plutôt que par la demande initiale. La documentation permet
la poursuite du travail sans réinterpréter les décisions dans un nouveau chat.
