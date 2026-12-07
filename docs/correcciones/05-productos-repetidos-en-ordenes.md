# 05 — Productos repetidos en una orden

## Problema

Las líneas de las órdenes tienen como clave primaria `(id_orden, id_producto)`
(`linea_retiro` y `linea_compra`). Si el frontend mandaba el mismo producto en dos
líneas:

```json
{ "lineasRetiro": [ { "idProducto": 1, "cantidad": 2 }, { "idProducto": 1, "cantidad": 3 } ] }
```

el segundo `INSERT` violaba la PK. La excepción de base
(`DataIntegrityViolationException`) caía en el handler genérico de `RuntimeException` y
el cliente recibía un **500 con el texto del error SQL**. En las órdenes de retiro
además el error salía después de haber guardado la orden y la primera línea (la
transacción hacía rollback, pero se hacía trabajo de más).

## Solución

`PickOrderService` y `PurchaseOrderService` validan al principio de `create` y
`update` que ningún producto se repita (helper `rechazarProductosRepetidos`, con un
`HashSet`). Si se repite, responden 400:

```
El producto 1 está repetido en la orden; unificá las cantidades en una sola línea
```

Se eligió rechazar en lugar de sumar las cantidades en silencio: es más predecible y
deja que el frontend muestre el error al lado del formulario.

## Archivos

- `service/PickOrderService.java`, `service/PurchaseOrderService.java`.
- Tests: `create_repeatedProduct_throwsBeforeSaving` en `PickOrderServiceTest` y
  `PurchaseOrderServiceTest`.

## Relacionado

El handler de errores también se ajustó para que un error de integridad de la base
nunca vuelva a mostrar SQL al cliente (ver 06).
