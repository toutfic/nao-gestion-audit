-- Ce fichier s'exécute une seule fois dans chaque base dédiée. Liquibase et
-- Keycloak possèdent leurs tables, sans droits de superutilisateur du serveur.
-- psql échappe la valeur fournie par le lanceur avant son passage à PostgreSQL.
\getenv runtime_password NAO_RUNTIME_PASSWORD
CREATE ROLE workspace LOGIN PASSWORD :'runtime_password' NOSUPERUSER NOCREATEROLE NOCREATEDB;
GRANT CONNECT ON DATABASE nao TO workspace;
GRANT USAGE, CREATE ON SCHEMA public TO workspace;
