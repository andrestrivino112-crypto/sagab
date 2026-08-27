\set ON_ERROR_STOP on
\pset tuples_only on
\pset format unaligned
\pset fieldsep '\t'

SELECT format(
           'SELECT %L, count(*) FROM %I.%I;',
           schemaname || '.' || tablename,
           schemaname,
           tablename
       )
  FROM pg_tables
 WHERE schemaname IN ('sagab', 'auditoria')
 ORDER BY schemaname, tablename
\gexec
