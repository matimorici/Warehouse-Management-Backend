-- ============================================================================
-- WMS — Migración V11: historial de reactivaciones de usuarios
-- Flyway — PostgreSQL
-- ============================================================================
-- Reactivar un usuario limpia usuario.fecha_baja / id_usuario_baja. Para no
-- perder la trazabilidad, antes se copia acá la baja que se deshace y quién
-- y cuándo la deshizo. La auditoría de bajas (/api/reportes/auditoria/bajas)
-- sigue mostrando esas bajas.
--
-- Detalle: docs/correcciones/17-reactivar-usuarios.md
-- ============================================================================

CREATE TABLE usuario_reactivacion (
    id_reactivacion          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_usuario               BIGINT    NOT NULL REFERENCES usuario(id_usuario),
    fecha_baja_anterior      TIMESTAMP NOT NULL,
    id_usuario_baja_anterior BIGINT    REFERENCES usuario(id_usuario),
    fecha_reactivacion       TIMESTAMP NOT NULL,
    id_usuario_reactivacion  BIGINT    NOT NULL REFERENCES usuario(id_usuario)
);

CREATE INDEX idx_usuario_reactivacion_usuario ON usuario_reactivacion(id_usuario);
CREATE INDEX idx_usuario_reactivacion_fecha_baja ON usuario_reactivacion(fecha_baja_anterior);
