-- URGENTE: ejecutar en MySQL del servidor LSNLS.
-- Mata transacciones abiertas que provocan "Lock wait timeout"
-- al reciclar/reutilizar (combo 915, jornada 326, etc.).

SELECT trx_mysql_thread_id AS kill_id, trx_started, trx_state,
       trx_rows_locked, LEFT(IFNULL(trx_query,''), 180) AS query
FROM information_schema.innodb_trx
ORDER BY trx_started;

-- Copia cada kill_id y ejecuta, por ejemplo:
-- KILL 123;

-- Atajo: generar los KILL (revisa antes de ejecutar el resultado):
SELECT CONCAT('KILL ', trx_mysql_thread_id, ';') AS stmt
FROM information_schema.innodb_trx;

-- Si la tabla sale vacía y sigue fallando: reinicia el servicio MySQL.
