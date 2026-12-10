-- Sobrantes del reciclaje: deben quedar aprobada + liberada
-- SIN quitarlas de combos_preguntas (el enlace al 916/600 puede permanecer).

UPDATE preguntas
SET estado = CASE WHEN estado = 'usada' THEN 'aprobada' ELSE estado END,
    estado_disponibilidad = 'liberada'
WHERE id IN (3709, 7151)
  AND estado <> 'rechazada';

-- 9618 es la usada del 916 → no tocar
-- 9613 es la usada del 600 → no tocar

SELECT id, estado, estado_disponibilidad
FROM preguntas
WHERE id IN (3709, 7151, 9618, 9613);

SELECT combo_id, pregunta_id
FROM combos_preguntas
WHERE pregunta_id IN (3709, 7151);
