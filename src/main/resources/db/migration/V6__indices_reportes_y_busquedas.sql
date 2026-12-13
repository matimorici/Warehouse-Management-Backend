-- ============================================================================
-- WMS — Migración V6: índices para reportes y búsquedas frecuentes
-- Flyway — PostgreSQL
-- ============================================================================
-- Los reportes por período filtran por fecha y unen las líneas por producto,
-- pero esas columnas no tenían índice: con muchas órdenes, PostgreSQL tenía
-- que recorrer las tablas completas en cada pedido.
--
-- Todos usan IF NOT EXISTS para que la migración no falle en bases donde
-- alguien ya creó el índice a mano. No se usa CONCURRENTLY porque Flyway
-- corre cada migración dentro de una transacción; con el volumen actual la
-- creación tarda milisegundos.
--
-- Detalle: docs/correcciones/07-indices.md
-- ============================================================================

-- Reportes de retiros (más retirados, sin rotación, por período, actividad).
CREATE INDEX IF NOT EXISTS idx_orden_retiro_fecha_hora ON orden_retiro(fecha_hora);
CREATE INDEX IF NOT EXISTS idx_linea_retiro_producto   ON linea_retiro(id_producto);

-- Reportes de compras (resumen por proveedor y ranking).
CREATE INDEX IF NOT EXISTS idx_orden_compra_fecha_hora      ON orden_compra(fecha_hora);
CREATE INDEX IF NOT EXISTS idx_orden_compra_fecha_recepcion ON orden_compra(fecha_recepcion);
CREATE INDEX IF NOT EXISTS idx_linea_compra_producto        ON linea_compra(id_producto);

-- Ranking de proveedores (valoraciones por período).
CREATE INDEX IF NOT EXISTS idx_valoracion_proveedor_fecha_hora ON valoracion_proveedor(fecha_hora);

-- Baja de ubicación: "¿algún producto está hoy en esta ubicación?".
CREATE INDEX IF NOT EXISTS idx_movimiento_ubicacion_hasta ON movimiento_fisico(id_ubicacion_hasta);

-- Login y CurrentUserProvider buscan por CUIL en cada operación con actor.
-- No es UNIQUE a propósito: la unicidad hoy la garantiza el service y una
-- base con duplicados históricos haría fallar la migración.
CREATE INDEX IF NOT EXISTS idx_usuario_cuil ON usuario(cuil);

-- Redundante: la restricción UNIQUE de producto.codigo_barras ya crea su
-- propio índice. Tener dos solo agrega costo en cada INSERT/UPDATE.
DROP INDEX IF EXISTS idx_producto_codigo_barras;
