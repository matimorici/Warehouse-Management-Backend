# 03 — Dar de baja un producto ya no deja órdenes trabadas

## Problema

`ProductService.deleteById` solo exigía `cantidadDisponible == 0`. Pero
`ajustarStock` rechaza cualquier producto dado de baja ("Producto no encontrado"), y
varias operaciones sobre órdenes **ya existentes** pasan por ahí:

| Caso | Qué pasaba |
|------|------------|
| Orden de compra `PENDIENTE` con el producto, y el producto se da de baja | `receive` falla: la orden no se puede recibir nunca. Solo queda borrarla. |
| Orden de retiro con el producto, y el producto se da de baja (es fácil: el retiro deja el disponible en 0) | `update` y `deleteById` revierten el stock con `ajustarStock` y fallan: la orden no se puede editar ni dar de baja. |
| Orden de compra `RECIBIDA` con el producto | Igual: no se puede dar de baja la orden. |

## Solución

Dos cambios que se complementan.

### 1. No se puede dar de baja un producto que se está esperando

`deleteById` agrega una regla: si el producto está en alguna orden de compra activa
en estado `PENDIENTE`, responde 400 con
`"No se puede dar de baja un producto incluido en órdenes de compra pendientes"`.
Es la misma idea que ya tenía `ProveedorService` con los proveedores.

La consulta está en `PurchaseOrderLineRepository.existsProductInActiveOrderWithStatus`
(JPQL; el estado se pasa como parámetro para no escribir el enum anidado en la query).

### 2. Separar "aplicar" de "revertir" stock

- `ajustarStock(id, ...)`: aplica un movimiento **nuevo** (crear o editar un retiro,
  recibir una compra). Sigue exigiendo producto activo: no tiene sentido retirar un
  producto dado de baja.
- `revertirStock(id, ...)`: **deshace** un movimiento que ya se había aplicado (editar
  o dar de baja una orden). No pregunta si el producto está activo: el stock se movió
  cuando el producto existía y la reversión tiene que poder hacerse igual.

Las dos usan el mismo `UPDATE` atómico (ver 01), así que la reversión también falla
con un mensaje claro si dejaría alguna cantidad negativa.

Dónde se usa cada una:

| Operación | Método |
|-----------|--------|
| `PickOrderService.create` / líneas nuevas de `update` | `ajustarStock` |
| `PickOrderService` líneas viejas de `update`, `deleteById` | `revertirStock` |
| `PurchaseOrderService.receive` | `ajustarStock` |
| `PurchaseOrderService.deleteById` de una orden `RECIBIDA` | `revertirStock` |

## Archivos

- `repository/PurchaseOrderLineRepository.java`: nueva consulta.
- `service/ProductService.java`: regla en `deleteById`, nuevo `revertirStock`,
  `aplicarAjuste` privado compartido.
- `service/PickOrderService.java`, `service/PurchaseOrderService.java`: las reversiones
  usan `revertirStock`.
- Tests: `ProductServiceTest` (`deleteById_inPendingPurchaseOrder_throws`,
  `revertirStock_deletedProduct_stillAppliesUpdate`) y los `verify` de reversión en
  `PickOrderServiceTest` / `PurchaseOrderServiceTest`.

## Datos viejos

Si en la base ya hay productos dados de baja que figuran en órdenes `PENDIENTE`, esas
órdenes siguen sin poder recibirse (correcto: el producto no existe más). Se pueden
dar de baja sin problema, porque una orden `PENDIENTE` no movió stock. Para
encontrarlas:

```sql
SELECT o.id_orden_compra, p.id_producto, p.nombre_producto
FROM orden_compra o
JOIN linea_compra l USING (id_orden_compra)
JOIN producto p ON p.id_producto = l.id_producto
WHERE o.estado = 'PENDIENTE' AND o.fecha_baja IS NULL AND p.fecha_baja IS NOT NULL;
```
