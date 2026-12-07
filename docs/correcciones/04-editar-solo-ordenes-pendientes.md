# 04 — Solo se editan órdenes de compra pendientes

## Problema

`PUT /api/ordenes-compra/{id}` aceptaba cualquier estado:

- **`RECIBIDA`**: revertía el stock de las líneas viejas y aplicaba el de las nuevas.
  Es decir, cambiaba en silencio qué mercadería entró al depósito en una fecha pasada.
  Los reportes de compras y el ranking de proveedores se recalculaban sobre datos
  reescritos, y si parte de lo recibido ya se había retirado, la reversión fallaba a
  mitad de camino.
- **`CANCELADA`**: se podía editar una orden cerrada (hoy no existe el endpoint de
  cancelación, pero el estado está en el modelo y el chequeo protege a futuro).

## Solución

`PurchaseOrderService.update` responde 400 con
`"Solo se puede editar una orden de compra pendiente"` si la orden no está `PENDIENTE`.

Con eso desaparece toda la rama de "revertir y volver a aplicar stock" del `update`:
una orden pendiente no movió stock, así que alcanza con reemplazar proveedor y líneas.
El método quedó más corto y sin caminos que puedan dejar el stock a medio actualizar.

## ¿Y si recibieron mal una orden?

Lo correcto es corregir con un movimiento nuevo y no reescribir la historia. Opciones
(para decidir en equipo, no implementadas):

1. Dar de baja la orden recibida (revierte su stock, queda en la auditoría de bajas) y
   cargar una nueva con las cantidades correctas.
2. Un ajuste de stock manual con motivo (ver pendientes en `README.md` de esta carpeta).

## Archivos

- `service/PurchaseOrderService.java`: chequeo de estado; se borró la rama `wasReceived`.
- `PurchaseOrderServiceTest`: `update_recibida_throwsAndDoesNotTouchStock` y
  `update_cancelada_throws` reemplazan a los dos tests que cubrían la edición de
  órdenes recibidas.
- `AGENTS.md`: regla de negocio actualizada.
