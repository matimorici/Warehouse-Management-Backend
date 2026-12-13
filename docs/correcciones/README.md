# Correcciones de lógica de negocio y rendimiento

Revisión del backend hecha en diciembre de 2026 sobre `main` (`7bd6578`). Cada archivo
explica **qué estaba mal, por qué importa, cómo se resolvió** y qué tests cubren el
cambio. Hay un commit por archivo, en el mismo orden.

> **Estado:** la suite completa pasa y los casos principales (retiros simultáneos, edición
> de órdenes, errores, bajas y reactivaciones, proveedores adicionales, paginación y
> refresco de reportes) se probaron con la app levantada sobre PostgreSQL.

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
| 12 | [12-errores-de-negocio.md](12-errores-de-negocio.md) | Stock insuficiente / orden cancelada → 409; el 500 genérico ya no muestra detalles internos. |
| 13 | [13-proveedores-por-producto.md](13-proveedores-por-producto.md) | Las órdenes de compra solo aceptan productos del proveedor; un producto puede tener proveedores adicionales (V8) y el 409 trae los ids para ofrecer asociarlo. |
| 16 | [16-cuil-unico.md](16-cuil-unico.md) | CUIL `UNIQUE` en la base (V10) y normalizado a `XX-XXXXXXXX-X`; con o sin guiones es el mismo usuario, también en el login. |
| 17 | [17-reactivar-usuarios.md](17-reactivar-usuarios.md) | `POST /api/usuarios/{id}/reactivar` con historial (V11); el alta con el CUIL de alguien dado de baja ofrece reactivarlo. |
| 18 | [18-reactivar-productos-proveedores-ubicaciones.md](18-reactivar-productos-proveedores-ubicaciones.md) | Reactivación de productos, proveedores y ubicaciones con historial (V12); el alta con un código de barras o CUIT de un registro dado de baja ofrece reactivarlo. |

## Rendimiento

| # | Archivo | Resumen |
|---|---------|---------|
| 07 | [07-indices.md](07-indices.md) | Migración V6: índices para los filtros de los reportes y búsquedas por CUIL; se borra un índice duplicado. |
| 08 | [08-guardado-en-lote.md](08-guardado-en-lote.md) | Las líneas de órdenes se guardan en lote y sin `SELECT` previo. Incluye el arreglo del orden `DELETE`/`INSERT` al editar una orden. |
| 09 | [09-config-y-listado-de-productos.md](09-config-y-listado-de-productos.md) | `show-sql` apagado en la config base; el listado de productos trae solo el stock de los activos. |
| 14 | [14-paginacion-movimientos.md](14-paginacion-movimientos.md) | `GET /api/movimientos-fisicos` paginado (`page`, `size`), más recientes primero. |
| 15 | [15-cache-de-reportes.md](15-cache-de-reportes.md) | Reportes por período desde vistas materializadas con totales diarios (V9), refresco cada 30 min o a pedido, header `X-Reporte-Datos-Hasta`. |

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
- "Stock insuficiente" y "orden cancelada" responden **409** (antes 500); cualquier 500
  responde `"Error interno del servidor"` sin detalles.
- Una orden de compra con un producto que el proveedor no vende responde **409** con
  `codigo: "PRODUCTO_SIN_PROVEEDOR"`, `idProducto` e `idProveedor`; para resolverlo,
  `POST /api/productos/{idProducto}/proveedores/{idProveedor}`.
- `GET /api/movimientos-fisicos` devuelve `{ content, page, size, totalElements, totalPages }`
  en lugar de un array (**incompatible**).
- Los reportes por período traen el header `X-Reporte-Datos-Hasta`; nuevo
  `POST /api/reportes/refrescar` para actualizarlos al momento.
- El CUIL se puede escribir con o sin guiones (alta y login); se guarda como `XX-XXXXXXXX-X`.
- `POST /api/usuarios` con el CUIL de un usuario dado de baja responde **409** con
  `codigo: "USUARIO_DADO_DE_BAJA"` e `idUsuario`; para resolverlo,
  `POST /api/usuarios/{idUsuario}/reactivar`.
- Lo mismo para productos (código de barras → `PRODUCTO_DADO_DE_BAJA`, `idProducto`) y
  proveedores (CUIT → `PROVEEDOR_DADO_DE_BAJA`, `idProveedor`); nuevos
  `POST /api/{productos,proveedores,ubicaciones}/{id}/reactivar`.

## Decisiones tomadas

1. **`cantidad_pendiente`** = lo pedido a proveedores y no recibido (10, 11).
2. **Sobrescritura manual de stock**: se mantiene; los operarios pueden corregir el
   stock disponible a mano (decisión del equipo).
3. **Proveedor de los productos en órdenes de compra**: se valida, con proveedores
   adicionales por producto (13).
4. **Errores de negocio en 500**: resuelto (12).
5. **Paginación**: solo movimientos físicos, el único listado que crece sin límite (14).

## Pendiente

- Cambio de contraseña: que el administrador le asigne una nueva a un usuario (ver 17).
- Cerrar las sesiones abiertas al dar de baja un usuario.
- Adaptar el frontend a los cambios de arriba.
- CUIL duplicados reales (casos de ANSES): hoy la base los rechaza; propuesta en 16.
- Si el backend llega a correr en más de una instancia: ShedLock para el refresco de
  reportes (ver 15).
