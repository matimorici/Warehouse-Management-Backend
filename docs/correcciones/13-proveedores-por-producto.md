# 13 — Una orden de compra solo acepta productos de su proveedor (y proveedores adicionales)

## Problema

Cada producto tiene un proveedor (`producto.id_proveedor`), pero una orden de compra
aceptaba **cualquier** producto, fuera o no de ese proveedor. Se podía "comprarle"
tornillos a la empresa de lubricantes, y los reportes de compras por proveedor
mezclaban productos ajenos.

Al mismo tiempo, en la práctica un mismo producto se puede comprar a más de un
proveedor. Validar contra un único proveedor habría impedido comprarle al segundo.

## Solución

1. **Proveedores adicionales.** Migración V8 crea `producto_proveedor`
   (`id_producto`, `id_proveedor`, `fecha_alta`, `id_usuario_alta`). El proveedor
   principal sigue siendo `producto.id_proveedor` (lo usan los reportes de stock por
   proveedor y la baja de proveedores); la tabla nueva guarda los **otros** a los que
   también se les compra.
2. **Validación.** `PurchaseOrderService.create` y `update` exigen que el proveedor de la
   orden venda cada producto: que sea el principal o esté en `producto_proveedor`
   (`ProductRepository.isSoldBySupplier`).
3. **Opción de agregarlo.** Si no lo vende, la respuesta es un **409** con datos para
   que el frontend ofrezca asociarlo en un clic:

```json
{
  "error": "El producto 7 no está asociado al proveedor 3. Se puede agregar como proveedor del producto.",
  "codigo": "PRODUCTO_SIN_PROVEEDOR",
  "idProducto": 7,
  "idProveedor": 3
}
```

   y el botón "Agregar proveedor" llama a
   `POST /api/productos/7/proveedores/3` y reintenta la orden.

## Endpoints nuevos

| Método | Ruta | Qué hace |
|--------|------|----------|
| `GET` | `/api/productos/{id}/proveedores` | Lista el principal (`principal: true`) y los adicionales activos |
| `POST` | `/api/productos/{id}/proveedores/{idProveedor}` | Agrega un proveedor adicional (201, devuelve la lista) |
| `DELETE` | `/api/productos/{id}/proveedores/{idProveedor}` | Quita un proveedor adicional (204) |

Reglas:

- No se puede agregar el principal ni uno ya asociado (400).
- No se puede quitar el principal (se cambia editando el producto) ni un proveedor que
  tiene órdenes de compra `PENDIENTE` con ese producto (400): la orden dejaría de ser
  válida.
- Quién y cuándo agregó cada proveedor queda en `id_usuario_alta` / `fecha_alta`.
- Permisos: los mismos que `/api/productos/**` (operario y administrador).

## Decisiones

- **Se mantiene `producto.id_proveedor`** en vez de pasar todo a la tabla nueva: así
  no cambian el alta de productos, los reportes ni la baja de proveedores.
- **409 y no 400**: el pedido es correcto, lo que falta es un dato (la asociación);
  además se distingue de los errores de validación del formulario.
- `ProductoProveedor` usa `Persistable`, igual que las líneas de órdenes (ver 08).

## Archivos

- `db/migration/V8__proveedores_adicionales_de_producto.sql`.
- `model/ProductoProveedor.java`, `repository/ProductoProveedorRepository.java`,
  `service/ProductoProveedorService.java`, `controller/ProductoProveedorController.java`,
  `dto/ProductoProveedorResponseDTO.java`.
- `exception/ProductoSinProveedorException.java` (extiende `ConflictException`) y su
  handler en `GlobalExceptionHandler`.
- `ProductRepository.isSoldBySupplier`,
  `PurchaseOrderLineRepository.existsProductInActiveOrderOfSupplierWithStatus`.
- `PurchaseOrderService`: validación en `create` y `update`.
- Tests: `ProductoProveedorServiceTest` (nuevo), `PurchaseOrderServiceTest`
  (`create_productNotSoldBySupplier_throwsWithIds`), `PurchaseOrderControllerTest`
  (cuerpo del 409), `RoleAuthorizationTest` (rutas nuevas).

## Datos existentes

Si hay órdenes `PENDIENTE` con productos de otro proveedor, se pueden **recibir** igual
(recibir no revalida), pero no editar hasta asociar el proveedor. Para encontrarlas:

```sql
SELECT o.id_orden_compra, l.id_producto, o.id_proveedor
FROM orden_compra o
JOIN linea_compra l ON l.id_orden_compra = o.id_orden_compra
JOIN producto p ON p.id_producto = l.id_producto
WHERE o.estado = 'PENDIENTE' AND o.fecha_baja IS NULL
  AND p.id_proveedor <> o.id_proveedor
  AND NOT EXISTS (SELECT 1 FROM producto_proveedor pp
                  WHERE pp.id_producto = l.id_producto AND pp.id_proveedor = o.id_proveedor);
```
