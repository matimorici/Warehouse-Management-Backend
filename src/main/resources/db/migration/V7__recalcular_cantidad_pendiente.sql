-- ============================================================================
-- WMS — Migración V7: cantidad_pendiente = unidades pedidas y no recibidas
-- Flyway — PostgreSQL
-- ============================================================================
-- Hasta ahora las órdenes de retiro sumaban stock.cantidad_pendiente y nada
-- la descontaba, así que el valor guardado no significa nada. A partir de
-- esta versión, cantidad_pendiente son las unidades de órdenes de compra
-- PENDIENTE activas que todavía no llegaron:
--   * crear / editar / dar de baja una orden de compra pendiente la ajusta;
--   * recibirla pasa esas unidades de pendiente a disponible;
--   * los retiros ya no la tocan.
--
-- Esta migración deja los datos existentes en ese estado. cantidad_disponible
-- no cambia: los retiros siempre la descontaron correctamente.
--
-- Detalle: docs/correcciones/10-cantidad-pendiente.md
-- ============================================================================

-- 1. Productos sin fila de stock (bases viejas): se crea con ceros, porque
--    crear o recibir una orden de compra necesita la fila para ajustarla.
INSERT INTO stock (id_producto, fecha_hora, cantidad_disponible, cantidad_pendiente)
SELECT p.id_producto, LOCALTIMESTAMP, 0, 0
FROM producto p
WHERE NOT EXISTS (SELECT 1 FROM stock s WHERE s.id_producto = p.id_producto);

-- 2. Recalcular la cantidad pendiente desde las órdenes de compra pendientes.
UPDATE stock s
SET cantidad_pendiente = COALESCE((
        SELECT SUM(l.cantidad)
        FROM linea_compra l
        JOIN orden_compra o ON o.id_orden_compra = l.id_orden_compra
        WHERE l.id_producto = s.id_producto
          AND o.estado = 'PENDIENTE'
          AND o.fecha_baja IS NULL
    ), 0);
