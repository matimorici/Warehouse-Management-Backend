-- ============================================================================
-- WMS — Migración V8: proveedores adicionales de un producto
-- Flyway — PostgreSQL
-- ============================================================================
-- Cada producto sigue teniendo un proveedor principal (producto.id_proveedor).
-- Esta tabla registra los OTROS proveedores a los que también se les puede
-- comprar. Una orden de compra solo acepta productos cuyo proveedor principal
-- o alguno de los adicionales sea el proveedor de la orden.
--
-- Detalle: docs/correcciones/13-proveedores-por-producto.md
-- ============================================================================

CREATE TABLE producto_proveedor (
    id_producto     BIGINT    NOT NULL REFERENCES producto(id_producto),
    id_proveedor    BIGINT    NOT NULL REFERENCES proveedor(id_proveedor),
    fecha_alta      TIMESTAMP NOT NULL,
    id_usuario_alta BIGINT    REFERENCES usuario(id_usuario),
    PRIMARY KEY (id_producto, id_proveedor)
);

-- "¿Qué productos vende este proveedor?" (la PK ya cubre la búsqueda por producto).
CREATE INDEX idx_producto_proveedor_proveedor ON producto_proveedor(id_proveedor);
