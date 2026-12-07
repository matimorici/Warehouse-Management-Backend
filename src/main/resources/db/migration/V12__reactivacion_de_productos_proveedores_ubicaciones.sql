-- ============================================================================
-- WMS — Migración V12: historial de reactivaciones de productos, proveedores
-- y ubicaciones
-- Flyway — PostgreSQL
-- ============================================================================
-- Mismo criterio que V11 (usuarios): reactivar limpia fecha_baja /
-- id_usuario_baja de la fila; antes se copia acá la baja que se deshace y
-- quién y cuándo la deshizo, para que la auditoría de bajas no la pierda.
-- Una tabla por entidad para mantener las claves foráneas.
--
-- Detalle: docs/correcciones/18-reactivar-productos-proveedores-ubicaciones.md
-- ============================================================================

CREATE TABLE producto_reactivacion (
    id_reactivacion          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_producto              BIGINT    NOT NULL REFERENCES producto(id_producto),
    fecha_baja_anterior      TIMESTAMP NOT NULL,
    id_usuario_baja_anterior BIGINT    REFERENCES usuario(id_usuario),
    fecha_reactivacion       TIMESTAMP NOT NULL,
    id_usuario_reactivacion  BIGINT    NOT NULL REFERENCES usuario(id_usuario)
);
CREATE INDEX idx_producto_reactivacion_fecha_baja ON producto_reactivacion(fecha_baja_anterior);

CREATE TABLE proveedor_reactivacion (
    id_reactivacion          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_proveedor             BIGINT    NOT NULL REFERENCES proveedor(id_proveedor),
    fecha_baja_anterior      TIMESTAMP NOT NULL,
    id_usuario_baja_anterior BIGINT    REFERENCES usuario(id_usuario),
    fecha_reactivacion       TIMESTAMP NOT NULL,
    id_usuario_reactivacion  BIGINT    NOT NULL REFERENCES usuario(id_usuario)
);
CREATE INDEX idx_proveedor_reactivacion_fecha_baja ON proveedor_reactivacion(fecha_baja_anterior);

CREATE TABLE ubicacion_reactivacion (
    id_reactivacion          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_ubicacion             BIGINT    NOT NULL REFERENCES ubicacion(id_ubicacion),
    fecha_baja_anterior      TIMESTAMP NOT NULL,
    id_usuario_baja_anterior BIGINT    REFERENCES usuario(id_usuario),
    fecha_reactivacion       TIMESTAMP NOT NULL,
    id_usuario_reactivacion  BIGINT    NOT NULL REFERENCES usuario(id_usuario)
);
CREATE INDEX idx_ubicacion_reactivacion_fecha_baja ON ubicacion_reactivacion(fecha_baja_anterior);
