-- Reparación puntual: combo 915 en jornada 326 quedó a medias
-- (estado aprobado o adjudicado sin marca reaprovechado en historial).
-- Ejecutar en MySQL del servidor con autocommit ON / tras COMMIT de otras sesiones.

SELECT id, estado FROM combos WHERE id = 915;

SELECT id, jornada_id, combo_id, estado_asignacion, notas, fecha_asignacion
FROM historial_jornadas
WHERE combo_id = 915 AND jornada_id = 326
ORDER BY id;

UPDATE combos
SET estado = 'aprobado'
WHERE id = 915
  AND estado IN ('adjudicado', 'grabado', 'aprobado');

INSERT INTO historial_jornadas (
    jornada_id, combo_id, tipo_asignacion, estado_asignacion, fecha_asignacion, notas
)
SELECT 326, 915, 'COMBO', 'reaprovechado', NOW(),
       'Combo reutilizado - ahora disponible para otras jornadas'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM historial_jornadas
    WHERE jornada_id = 326 AND combo_id = 915 AND estado_asignacion = 'reaprovechado'
);

SELECT id, estado FROM combos WHERE id = 915;
SELECT id, jornada_id, combo_id, estado_asignacion, notas
FROM historial_jornadas
WHERE combo_id = 915 AND jornada_id = 326;
