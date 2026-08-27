\set ON_ERROR_STOP on

-- psql toma el secreto del entorno del proceso para que no aparezca en argv,
-- historial del shell ni salida de Compose.
\getenv migrator_password SAGAB_DB_MIGRATOR_PASSWORD
\if :{?migrator_password}
\else
  \echo 'ERROR: SAGAB_DB_MIGRATOR_PASSWORD no está disponible'
  \quit 64
\endif

\ir provision-roles.sql

