#!/bin/bash
# Keycloak importe le secret client à la création du realm. Les secrets ne
# figurent ni dans les arguments du processus ni dans la configuration Compose.
set -eu
KC_DB_PASSWORD=$(</run/secrets/identity_password)
NAO_OIDC_SECRET=$(</run/secrets/oidc_secret)
export KC_DB_PASSWORD NAO_OIDC_SECRET
exec /opt/keycloak/bin/kc.sh "$@"
