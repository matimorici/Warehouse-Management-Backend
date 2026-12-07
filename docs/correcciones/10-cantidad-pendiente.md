# 10 — `cantidad_pendiente` = lo pedido a proveedores que todavía no llegó

## Problema

`stock.cantidad_pendiente` no tenía un significado consistente:

- crear una orden de **retiro** hacía `disponible -= n` y `pendiente += n`;
- nada volvía a bajar `pendiente` (las órdenes de retiro no tienen un paso de
  "completar"; el retiro físico pasa en el mismo momento en que se registra);
- las órdenes de **compra** no la tocaban.

Resultado: el número solo crecía y aparecía en el reporte de stock bajo y en el de
stock por proveedor sin decir nada útil.

## Decisión

En el depósito hay un solo momento para el retiro (se registra cuando se saca la
mercadería), así que el retiro **solo descuenta disponible**. `cantidad_pendiente`
pasa a ser lo que se está **esperando de los proveedores**:

| Operación | `disponible` | `pendiente` |
|-----------|--------------|-------------|
| Crear orden de compra (n) | — | +n |
| Editar orden de compra pendiente | — | −viejas +nuevas |
| Recibir orden de compra | +n | −n |
| Dar de baja orden de compra `PENDIENTE` | — | −n |
| Dar de baja orden de compra `RECIBIDA` | −n | — |
| Crear / editar orden de retiro | −n | — |
| Dar de baja orden de retiro | +n | — |

Siempre vale: `pendiente` de un producto = suma de sus líneas en órdenes de compra
`PENDIENTE` activas. Con eso el reporte de stock bajo muestra, al lado de lo
disponible, cuánto está por llegar, que es justo lo que hace falta para decidir si
pedir más.

## Migración V7

`V7__recalcular_cantidad_pendiente.sql` deja los datos existentes con ese significado:

1. Crea la fila de `stock` (con ceros) para productos que no la tenían, porque las
   órdenes de compra ahora la ajustan al crearse.
2. Recalcula `cantidad_pendiente` de todos los productos sumando las líneas de las
   órdenes de compra `PENDIENTE` activas.

`cantidad_disponible` no se toca: los retiros siempre la descontaron bien.

Para comprobar después de arrancar que todo coincide (no debería devolver filas):

```sql
SELECT *
FROM (
    SELECT s.id_producto,
           s.cantidad_pendiente,
           COALESCE((SELECT SUM(l.cantidad)
                     FROM linea_compra l
                     JOIN orden_compra o ON o.id_orden_compra = l.id_orden_compra
                     WHERE l.id_producto = s.id_producto
                       AND o.estado = 'PENDIENTE'
                       AND o.fecha_baja IS NULL), 0) AS esperado
    FROM stock s
) x
WHERE x.cantidad_pendiente <> x.esperado;
```

## Por qué se guarda y no se calcula

Se podría calcular en cada consulta con la suma de arriba. Se mantiene la columna
porque ya la usan la API, el frontend y dos reportes, y todos los cambios pasan por el
mismo `UPDATE` atómico (ver 01) dentro de la transacción de la orden, así que no se
desincroniza. El commit siguiente cierra la otra fuente de desincronización:
editarla a mano.

## Archivos

- `service/PickOrderService.java`: los retiros ajustan solo `disponible`.
- `service/PurchaseOrderService.java`: `create`, `update`, `receive` y `deleteById`
  mueven `pendiente` según la tabla.
- `db/migration/V7__recalcular_cantidad_pendiente.sql`.
- Tests: `PickOrderServiceTest` (deltas de pendiente en 0) y `PurchaseOrderServiceTest`
  (`create` suma pendiente, `update_pendiente_replacesLinesAndMovesPendiente`, `receive`
  pasa de pendiente a disponible, `deleteById_pendiente_releasesPendienteAndMarksDeleted`).
- `AGENTS.md`, `README.md`: reglas de stock.

## Cómo probarlo a mano

1. Producto con disponible 0 y pendiente 0.
2. Crear orden de compra con 10 unidades → disponible 0, pendiente 10.
3. Recibirla → disponible 10, pendiente 0.
4. Crear orden de retiro de 3 → disponible 7, pendiente 0.
5. Crear otra orden de compra de 5 y darla de baja → pendiente vuelve a 0.
