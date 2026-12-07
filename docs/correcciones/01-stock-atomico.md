# 01 — Ajuste de stock atómico

## Problema

`ProductService.ajustarStock` hacía tres pasos separados:

1. leer la fila de `stock` (`findById`),
2. calcular la nueva cantidad en Java,
3. guardar (`save`).

Sin bloqueo ni `@Version`, dos pedidos simultáneos sobre el mismo producto se pisan
(*lost update*). Ejemplo con stock disponible = 8:

| Tiempo | Operario A (retira 5)  | Operario B (retira 5)  |
|--------|------------------------|------------------------|
| t1     | lee 8                  |                        |
| t2     |                        | lee 8                  |
| t3     | 8 − 5 ≥ 0 → guarda 3   |                        |
| t4     |                        | 8 − 5 ≥ 0 → guarda 3   |

Salieron 10 unidades pero el sistema dice que quedan 3, y el chequeo de "stock
insuficiente" no sirvió porque cada uno validó contra un valor viejo.

## Solución

Un único `UPDATE` que hace la cuenta y la validación dentro de la base:

```sql
UPDATE stock
SET cantidad_disponible = cantidad_disponible + :deltaDisponible,
    cantidad_pendiente  = cantidad_pendiente  + :deltaPendiente,
    fecha_hora = :ahora
WHERE id_producto = :idProducto
  AND cantidad_disponible + :deltaDisponible >= 0
  AND cantidad_pendiente  + :deltaPendiente  >= 0
```

- PostgreSQL bloquea la fila mientras dura el `UPDATE` (y hasta el fin de la
  transacción). Si B llega mientras A tiene la fila, B espera y **vuelve a evaluar el
  `WHERE` con el valor ya actualizado** (3 − 5 < 0 → no actualiza).
- El método devuelve la cantidad de filas actualizadas. `0` significa que no se
  aplicó: recién ahí se lee la fila para armar el mensaje correcto
  (`Stock no encontrado…`, `Stock disponible insuficiente…` o
  `Stock pendiente insuficiente…`).
- Antes, si `cantidad_pendiente` quedaba negativa, saltaba el `CHECK` de la base y
  el usuario recibía un 500 con el error SQL. Ahora se rechaza con un mensaje claro.

## Orden de los ajustes (deadlocks)

Con bloqueos de fila aparece otro riesgo: la orden X ajusta los productos `[A, B]` y
la orden Y ajusta `[B, A]` al mismo tiempo. X bloquea A, Y bloquea B, y cada una
espera a la otra → *deadlock* (PostgreSQL aborta una de las dos).

Por eso `PickOrderService` y `PurchaseOrderService` ahora recorren las líneas
**ordenadas por `idProducto`** antes de llamar a `ajustarStock` (helper
`porProducto`). Todas las transacciones bloquean en el mismo orden y no pueden
cruzarse.

## Archivos

- `repository/StockRepository.java`: nuevo `ajustarCantidades` (`@Modifying`, JPQL).
- `service/ProductService.java`: `ajustarStock` usa el `UPDATE`; `motivoAjusteRechazado`
  arma el mensaje de error.
- `service/PickOrderService.java`, `service/PurchaseOrderService.java`: helper
  `porProducto`.
- `ProductServiceTest`: los tests de `ajustarStock` verifican que se usa el `UPDATE`
  (sin `findById` + `save`) y cubren los tres motivos de rechazo.

## Cómo verificarlo a mano

Con la app corriendo y un producto con stock disponible 8, mandar dos
`POST /api/ordenes-retiro` de 5 unidades en paralelo (por ejemplo dos terminales con
`curl` y `&`). Debe crearse una sola y la otra responder "Stock disponible
insuficiente". Antes del cambio podían crearse las dos.
