# 07 — Índices para reportes y búsquedas (migración V6)

## Problema

V1 creó índices para las FKs principales, pero no para las columnas por las que
filtran los reportes nuevos. Por ejemplo, `productos/mas-retirados` hace:

```sql
FROM orden_retiro o
JOIN linea_retiro l ON l.id_orden_retiro = o.id_orden_retiro
WHERE o.fecha_hora >= :from AND o.fecha_hora < :toExclusive
```

Sin índice en `orden_retiro.fecha_hora`, PostgreSQL lee **toda** la tabla de órdenes
para quedarse con las del período. Con pocos datos no se nota; con un año de
operación es el primer cuello de botella de los reportes, antes que cualquier caché.

## Índices agregados

| Índice | Lo usan |
|--------|---------|
| `orden_retiro(fecha_hora)` | más retirados, sin rotación, retiros por período, actividad por operario |
| `linea_retiro(id_producto)` | sin rotación (`NOT EXISTS` por producto), `MAX` del último retiro |
| `orden_compra(fecha_hora)` | resumen de órdenes de compra |
| `orden_compra(fecha_recepcion)` | ranking de proveedores |
| `linea_compra(id_producto)` | chequeo de "producto en orden pendiente" (ver 03) |
| `valoracion_proveedor(fecha_hora)` | ranking de proveedores |
| `movimiento_fisico(id_ubicacion_hasta)` | baja de ubicación, ocupación |
| `usuario(cuil)` | login y `CurrentUserProvider` en cada operación con actor |

Y se **borra** `idx_producto_codigo_barras`: la restricción `UNIQUE` de esa columna
ya crea un índice idéntico. Dos índices iguales no aceleran nada y duplican el trabajo
en cada alta o edición de producto.

`movimiento_fisico(id_producto, fecha_hora)` no necesita índice nuevo: es la clave
primaria y ya sirve para "último movimiento de cada producto" (`DISTINCT ON` y
`LATERAL ... ORDER BY fecha_hora DESC LIMIT 1`).

## Decisiones

- **`IF NOT EXISTS`**: si alguien ya creó un índice a mano, la migración no falla.
- **Sin `CONCURRENTLY`**: Flyway corre cada migración en una transacción y
  `CREATE INDEX CONCURRENTLY` no puede ir dentro de una. Con el volumen actual el
  bloqueo dura milisegundos.
- **`usuario(cuil)` no es `UNIQUE`**: la unicidad la garantiza `UserService`, y una base
  con duplicados viejos haría fallar la migración al arrancar. Si se confirma que no hay
  duplicados (`SELECT cuil, COUNT(*) FROM usuario GROUP BY cuil HAVING COUNT(*) > 1`),
  conviene una V7 que lo pase a `UNIQUE`.

## Cómo verificarlo

Después de arrancar la app (Flyway aplica V6 solo):

```sql
EXPLAIN ANALYZE
SELECT l.id_producto, SUM(l.cantidad)
FROM orden_retiro o JOIN linea_retiro l USING (id_orden_retiro)
WHERE o.fecha_baja IS NULL AND o.fecha_hora >= '2026-01-01' AND o.fecha_hora < '2026-02-01'
GROUP BY 1;
```

Con pocas filas PostgreSQL puede seguir eligiendo `Seq Scan` (es más barato en tablas
chicas); el índice empieza a usarse solo cuando la tabla crece.
