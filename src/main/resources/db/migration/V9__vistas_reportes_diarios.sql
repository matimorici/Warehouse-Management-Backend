-- ============================================================================
-- WMS — Migración V9: totales diarios precalculados para los reportes por período
-- Flyway — PostgreSQL
-- ============================================================================
-- Los reportes por período (más retirados, retiros por período, actividad por
-- operario, resumen de órdenes de compra y ranking de proveedores) recorrían
-- las tablas de órdenes en cada pedido. Estas vistas materializadas guardan
-- los totales por DÍA y los reportes suman los días del rango pedido.
--
--   * Se refrescan con REFRESH MATERIALIZED VIEW CONCURRENTLY desde la app
--     (cron configurable + POST /api/reportes/refrescar). CONCURRENTLY no
--     bloquea las lecturas mientras se recalcula y necesita un índice UNIQUE.
--   * Se recalculan enteras: si se da de baja o se edita una orden vieja, el
--     próximo refresco lo refleja sin tener que rastrear qué días cambiaron.
--   * Guardan sumas y conteos, nunca promedios: un promedio de promedios
--     diarios sería incorrecto; el promedio se arma al consultar.
--   * reporte_refresco guarda cuándo fue el último refresco (los reportes lo
--     devuelven en el header X-Reporte-Datos-Hasta).
--
-- Detalle: docs/correcciones/15-cache-de-reportes.md
-- ============================================================================

-- Retiros por día y producto: "más retirados".
-- Cada orden tiene una sola línea por producto (PK), así que COUNT(*) = órdenes.
CREATE MATERIALIZED VIEW mv_retiro_dia_producto AS
SELECT CAST(o.fecha_hora AS date) AS dia,
       l.id_producto,
       COUNT(*)                   AS ordenes,
       SUM(l.cantidad)            AS unidades
FROM orden_retiro o
JOIN linea_retiro l ON l.id_orden_retiro = o.id_orden_retiro
WHERE o.fecha_baja IS NULL
GROUP BY 1, 2;
CREATE UNIQUE INDEX ux_mv_retiro_dia_producto ON mv_retiro_dia_producto (dia, id_producto);

-- Retiros por día y operario: "actividad por operario" y "retiros por período"
-- (cada orden es de un solo operario, así que sumar operarios no duplica órdenes).
CREATE MATERIALIZED VIEW mv_retiro_dia_usuario AS
SELECT CAST(o.fecha_hora AS date)             AS dia,
       o.id_usuario,
       COUNT(DISTINCT o.id_orden_retiro)      AS ordenes,
       COALESCE(SUM(l.cantidad), 0)           AS unidades,
       MAX(o.fecha_hora)                      AS ultima_actividad
FROM orden_retiro o
LEFT JOIN linea_retiro l ON l.id_orden_retiro = o.id_orden_retiro
WHERE o.fecha_baja IS NULL
GROUP BY 1, 2;
CREATE UNIQUE INDEX ux_mv_retiro_dia_usuario ON mv_retiro_dia_usuario (dia, id_usuario);

-- Movimientos físicos por día y operario: "actividad por operario".
CREATE MATERIALIZED VIEW mv_movimiento_dia_usuario AS
SELECT CAST(m.fecha_hora AS date) AS dia,
       m.id_usuario,
       COUNT(*)                   AS movimientos,
       MAX(m.fecha_hora)          AS ultima_actividad
FROM movimiento_fisico m
GROUP BY 1, 2;
CREATE UNIQUE INDEX ux_mv_movimiento_dia_usuario ON mv_movimiento_dia_usuario (dia, id_usuario);

-- Órdenes de compra por día de creación, proveedor y estado: "resumen de órdenes de compra".
CREATE MATERIALIZED VIEW mv_compra_dia_proveedor AS
SELECT CAST(o.fecha_hora AS date)        AS dia,
       o.id_proveedor,
       o.estado,
       COUNT(DISTINCT o.id_orden_compra) AS ordenes,
       COALESCE(SUM(l.cantidad), 0)      AS unidades
FROM orden_compra o
LEFT JOIN linea_compra l ON l.id_orden_compra = o.id_orden_compra
WHERE o.fecha_baja IS NULL
GROUP BY 1, 2, 3;
CREATE UNIQUE INDEX ux_mv_compra_dia_proveedor ON mv_compra_dia_proveedor (dia, id_proveedor, estado);

-- Órdenes recibidas por día de recepción y proveedor: "ranking de proveedores".
-- suma_dias / ordenes = promedio de días entre creación y recepción.
CREATE MATERIALIZED VIEW mv_recepcion_dia_proveedor AS
SELECT CAST(o.fecha_recepcion AS date)                                        AS dia,
       o.id_proveedor,
       COUNT(*)                                                               AS ordenes,
       SUM(EXTRACT(EPOCH FROM (o.fecha_recepcion - o.fecha_hora)) / 86400.0)  AS suma_dias
FROM orden_compra o
WHERE o.fecha_baja IS NULL
  AND o.estado = 'RECIBIDA'
  AND o.fecha_recepcion IS NOT NULL
GROUP BY 1, 2;
CREATE UNIQUE INDEX ux_mv_recepcion_dia_proveedor ON mv_recepcion_dia_proveedor (dia, id_proveedor);

-- Valoraciones por día y proveedor: "ranking de proveedores".
-- AVG ignora nulls, por eso se guarda la cantidad de tiempos informados aparte.
CREATE MATERIALIZED VIEW mv_valoracion_dia_proveedor AS
SELECT CAST(v.fecha_hora AS date) AS dia,
       v.id_proveedor,
       COUNT(*)                   AS valoraciones,
       SUM(v.tiempo_entrega)      AS suma_tiempo_entrega,
       COUNT(v.tiempo_entrega)    AS cantidad_tiempo_entrega
FROM valoracion_proveedor v
GROUP BY 1, 2;
CREATE UNIQUE INDEX ux_mv_valoracion_dia_proveedor ON mv_valoracion_dia_proveedor (dia, id_proveedor);

-- Cuándo se refrescaron las vistas por última vez (una sola fila).
CREATE TABLE reporte_refresco (
    id         SMALLINT  PRIMARY KEY CHECK (id = 1),
    fecha_hora TIMESTAMP NOT NULL
);
INSERT INTO reporte_refresco (id, fecha_hora) VALUES (1, LOCALTIMESTAMP);
