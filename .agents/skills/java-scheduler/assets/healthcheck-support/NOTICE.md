# Origine du code

Le mécanisme de healthcheck a été extrait et adapté d'un code portant la mention
`Copyright (C) 2019–2026 CALINFO`, sous GPL version 3 ou ultérieure. Les en-têtes
des sources adaptées conservent cette attribution et l'identifiant de licence.

Le package générique `dev.devopsteam.healthcheck` regroupe ici les composants
nécessaires. Il ne dépend d'aucun module applicatif privé. Les adaptations
comprennent le registre JDBC, les délais réseau bornés, l'ordre d'interception,
la relance contrôlée par le rôle Servlet et la reprise de l'enregistrement.

Texte de la licence : [GNU GPL version 3](https://www.gnu.org/licenses/gpl-3.0.html).
