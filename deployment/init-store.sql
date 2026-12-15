-- Exécuté uniquement dans un cluster neuf. Le compte applicatif possède ses tables
-- sans pouvoir gérer d'autres rôles. Le mot de passe reste dans le montage privé.
DO $bootstrap$
DECLARE
    runtime_password text := rtrim(pg_read_file('/run/secrets/runtime'), E'\r\n');
BEGIN
    IF length(runtime_password) < 32 THEN
        RAISE EXCEPTION 'Supply a runtime secret of at least 32 characters';
    END IF;
    EXECUTE format('CREATE ROLE workspace LOGIN NOSUPERUSER NOCREATEROLE NOCREATEDB PASSWORD %L', runtime_password);
END
$bootstrap$;
GRANT CONNECT ON DATABASE nao TO workspace;
GRANT USAGE, CREATE ON SCHEMA public TO workspace;
