# 11 — `cantidadPendiente` ya no se edita a mano

## Problema

Después de 10, `cantidad_pendiente` tiene que ser siempre la suma de las órdenes de
compra pendientes. Pero había tres formas de escribirle un número cualquiera:

- `POST /api/productos` aceptaba `cantidadPendiente` al crear el producto;
- `PUT /api/productos/{id}` la sobrescribía si venía en el body;
- `PUT /api/productos/{id}/stock` también.

Si alguien la bajaba a mano por debajo de lo pedido, al **recibir** la orden de compra
el `UPDATE` atómico (ver 01) rechazaba la operación con "Stock pendiente
insuficiente" y la orden quedaba sin poder recibirse. Si la subía, el reporte de stock
bajo mostraba mercadería "en camino" que nadie pidió.

## Solución

- Se quitó `cantidadPendiente` de `ProductCreateDTO` y de `StockUpdateDTO`. Los dos
  tienen `@JsonIgnoreProperties(ignoreUnknown = true)`: si el frontend la sigue
  mandando, se ignora y el pedido funciona igual.
- `ProductService.create` arranca la cantidad pendiente en 0 (un producto nuevo no
  tiene órdenes de compra); `update` y `updateStock` ya no la tocan.
- Las respuestas (`ProductResponseDTO`, `StockResponseDTO`) la siguen mostrando.

La única forma de cambiarla ahora es crear, editar, recibir o dar de baja una orden de
compra.

## Qué no se tocó

`cantidadDisponible` se sigue pudiendo sobrescribir con los mismos endpoints. Eso es el
punto 2 de pendientes del `README.md` de esta carpeta (ajuste manual con motivo, solo
para administrador, como delta). Queda para decidir en equipo.

## Archivos

- `dto/ProductCreateDTO.java`, `dto/StockUpdateDTO.java`.
- `service/ProductService.java`.
- `ProductServiceTest`: el helper `dto(...)` ya no recibe pendiente;
  `create_withBarcode_setsProvidedDisponibleAndZeroPendiente`, y la edición conserva la
  pendiente existente.
- `AGENTS.md`: tabla de endpoints de productos.

## Impacto en el frontend

Sacar el campo "cantidad pendiente" de los formularios de alta/edición de producto y de
ajuste de stock: ya no tiene efecto. Mostrarlo en listados sigue teniendo sentido
("en camino").
