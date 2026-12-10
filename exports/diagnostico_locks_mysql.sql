-- =============================================================================
-- BLOQUEOS al reciclar/reutilizar (p.ej. combo 915 en jornada 326)
-- Ejecutar en MySQL del SERVIDOR. El combo 915 SÍ es reciclable (adjudicado+3);
-- si la UI se queda pillada es un Lock wait, no una regla de negocio.
-- =============================================================================

-- 1) Transacciones abiertas
SELECT trx_id, trx_state, trx_started, trx_mysql_thread_id,
       trx_rows_locked, trx_rows_modified, LEFT(IFNULL(trx_query,''), 200) AS query
FROM information_schema.innodb_trx
ORDER BY trx_started;

-- 2) Conexiones lentas / activas
SELECT p.id, p.user, p.host, p.db, p.command, p.time, p.state,
       LEFT(IFNULL(p.info,''), 160) AS info
FROM information_schema.processlist p
WHERE p.command <> 'Sleep' OR p.time > 5
ORDER BY p.time DESC;

-- 3) Quién bloquea a quién
SELECT waiting.trx_id AS waiting_trx,
       waiting.trx_mysql_thread_id AS waiting_thread,
       blocking.trx_id AS blocking_trx,
       blocking.trx_mysql_thread_id AS blocking_thread,
       LEFT(IFNULL(blocking.trx_query,''), 160) AS blocking_query
FROM information_schema.innodb_lock_waits w
JOIN information_schema.innodb_trx waiting ON waiting.trx_id = w.requesting_trx_id
JOIN information_schema.innodb_trx blocking ON blocking.trx_id = w.blocking_trx_id;

-- 4) Matar el bloqueador (sustituye N por blocking_thread de arriba):
-- KILL N;

-- Si no hay filas en innodb_trx pero sigue fallando: reinicia MySQL o la app.
