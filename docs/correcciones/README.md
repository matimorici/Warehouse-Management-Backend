# Correcciones de lógica de negocio y rendimiento

Revisión del backend hecha en diciembre de 2026 sobre `main` (`7bd6578`). Cada archivo
explica **qué estaba mal, por qué importa, cómo se resolvió** y qué tests cubren el
cambio. Hay un commit por archivo, en el mismo orden.

> **Importante:** estos cambios se hicieron sin poder compilar ni correr los tests (el
> entorno no tenía acceso a Maven Central). Antes de pushear, correr `./mvnw test` y
> probar a mano los casos que indica cada archivo, sobre todo 01 y 08.

## Lógica de negocio

| # | Archivo | Resumen |
|---|---------|---------|
| 01 | [01-stock-atomico.md](01-stock-atomico.md) | Dos retiros simultáneos del mismo producto se pisaban (*lost update*). Ahora el ajuste es un único `UPDATE` atómico y las órdenes bloquean filas en orden de `idProducto`. |
| 02 | [02-usuario-de-la-sesion.md](02-usuario-de-la-sesion.md) | Retiros y movimientos tomaban el usuario del body: cualquiera podía registrar a nombre de otro. Ahora sale de la sesión. |
| 03 | [03-bajas-de-producto-y-ordenes.md](03-bajas-de-producto-y-ordenes.md) | Dar de baja un producto dejaba órdenes sin poder recibirse, editarse o borrarse. Nueva regla de baja + `revertirStock`. |
| 04 | [04-editar-solo-ordenes-pendientes.md](04-editar-solo-ordenes-pendientes.md) | Se podían editar órdenes de compra recibidas (reescribiendo stock e historia) o canceladas. |
| 05 | [05-productos-repetidos-en-ordenes.md](05-productos-repetidos-en-ordenes.md) | Un producto repetido en una orden daba 500 con SQL. Ahora 400 con mensaje claro. |
| 06 | [06-codigos-de-error.md](06-codigos-de-error.md) | "No encontrado" → 404, errores de integridad → 409 sin SQL, 500 logueado y a prueba de mensajes `null`. |
| 10 | [10-cantidad-pendiente.md](10-cantidad-pendiente.md) | `cantidad_pendiente` pasa a ser lo pedido a proveedores y no recibido. Los retiros solo descuentan disponible; migración V7 recalcula los datos. |
| 11 | [11-pendiente-no-editable.md](11-pendiente-no-editable.md) | `cantidadPendiente` deja de editarse a mano (alta/edición de producto y ajuste de stock), para que siempre coincida con las órdenes de compra. |

## Rendimiento

| # | Archivo | Resumen |
|---|---------|---------|
| 07 | [07-indices.md](07-indices.md) | Migración V6: índices para los filtros de los reportes y búsquedas por CUIL; se borra un índice duplicado. |
| 08 | [08-guardado-en-lote.md](08-guardado-en-lote.md) | Las líneas de órdenes se guardan en lote y sin `SELECT` previo. Incluye el arreglo del orden `DELETE`/`INSERT` al editar una orden (probable bug existente). |
| 09 | [09-config-y-listado-de-productos.md](09-config-y-listado-de-productos.md) | `show-sql` apagado en la config base; el listado de productos trae solo el stock de los activos. |

## Cambios visibles para el frontend

- `POST /api/ordenes-retiro` y `POST /api/movimientos-fisicos` ya no usan
  `idUsuario`/`idUser` del body (si se mandan, se ignoran). Conviene sacarlos.
- "No encontrado" responde **404** (antes 500, o 400 en movimientos).
- Errores de integridad de la base responden **409** con un mensaje genérico.
- `PUT /api/ordenes-compra/{id}` responde **400** si la orden no está `PENDIENTE`.
- `DELETE /api/productos/{id}` responde **400** si el producto está en una orden de
  compra pendiente.
- Una orden con un producto repetido responde **400**.
- `cantidadPendiente` ahora es lo pedido a proveedores y no recibido (ver 10): los retiros
  ya no la suman y las órdenes de compra sí.
- `cantidadPendiente` ya no se acepta en `POST/PUT /api/productos` ni en
  `PUT /api/productos/{id}/stock` (se ignora si se manda; ver 11).

## Pendientes que necesitan una decisión del equipo

Estos puntos salieron de la misma revisión pero **no se implementaron**: cambian el
modelo o el contrato con el frontend, y conviene acordarlos antes.

1. ~~**¿Qué significa `cantidad_pendiente`?**~~ Resuelto en 10: lo pedido a proveedores y no recibido.
2. **Sobrescritura manual de stock.** `PUT /api/productos/{id}` (si trae cantidades) y
   `PUT /api/productos/{id}/stock` reemplazan las cantidades por un número fijo, los puede
   usar cualquier operario y no queda registro. Si el formulario de edición de producto
   reenvía una cantidad vieja, borra los retiros/recepciones que pasaron en el medio.
   Propuesta: sacar las cantidades del DTO de edición y dejar un ajuste manual solo para
   `ADMINISTRADOR`, con motivo, como delta (`+5`/`-3`) y no como valor absoluto.
3. **Productos de otro proveedor en una orden de compra.** Cada producto tiene un único
   proveedor, pero una orden de compra acepta productos de cualquiera. ¿Se valida que
   coincidan?
4. **Errores de negocio que todavía son 500.** `"Stock disponible insuficiente"`, `"No se
   puede recibir una orden cancelada"` y similares son errores del cliente. Pasarlos a
   400/409 (ver 06).
5. **Paginación** de `GET /api/productos`, `/api/ordenes-retiro`, `/api/ordenes-compra` y
   `/api/movimientos-fisicos` (esta última solo crece). Cambia el formato de respuesta.
6. **`usuario.cuil` como `UNIQUE`** en la base, después de verificar que no hay duplicados
   (ver 07).

## Próximo paso: caché de reportes

La idea de guardar resultados de reportes y refrescarlos con un cron sigue en pie y se
apoya en estos cambios (sobre todo en los índices de 07). El plan propuesto:

- Los reportes de **estado actual** (stock bajo, stock por proveedor, ubicación actual,
  ocupación) siguen en vivo: son baratos y cachearlos los volvería incorrectos. Un cron
  puede sumar una **foto diaria de stock** (`stock_diario`) para tener evolución histórica.
- Los reportes **por período** pasan a leer **vistas materializadas con totales por día**
  (por producto, por usuario, por proveedor), refrescadas con
  `REFRESH MATERIALIZED VIEW CONCURRENTLY` desde un `@Scheduled` de Spring. Un rango
  cualquiera se resuelve sumando días. Guardar sumas y conteos (no promedios) para poder
  combinarlos.
- Se eligen vistas materializadas y no tablas propias porque las órdenes viejas pueden
  darse de baja o editarse: la vista se recalcula entera y no hace falta rastrear qué
  días cambiaron.
- Devolver `datosHasta` en la respuesta para que el frontend muestre qué tan frescos son
  los datos.
