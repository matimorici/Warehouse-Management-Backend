# 09 — `show-sql` apagado y listado de productos más liviano

Dos ajustes chicos de rendimiento.

## `spring.jpa.show-sql=false`

Estaba en `true` en `application.properties`, que es la configuración base (también la
de producción). Cada consulta se imprimía por consola: en un depósito con varios
operarios eso es mucho I/O de logs y además expone datos en la salida estándar.

Ahora está en `false` por defecto. Para verlo en desarrollo, agregar
`spring.jpa.show-sql=true` en el `application-local.properties` propio (el `.example`
tiene la línea comentada).

## `ProductService.findAll` trae solo el stock que muestra

El fix anterior del N+1 (TODO, ítem 6) cargaba **toda** la tabla `stock` con
`findAll()`, incluido el stock de los productos dados de baja, que después se
descartaba. Ahora:

1. trae los productos activos;
2. pide el stock solo de esos ids con `findAllById(ids)` (un `WHERE id_producto IN (...)`).

Siguen siendo 2 consultas en total, pero la segunda no crece con los productos dados
de baja.

## Archivos

- `application.properties`, `application-local.properties.example`.
- `service/ProductService.java`.
- `ProductServiceTest.findAll_includesStockAndOnlyActiveProducts`: espera
  `findAllById` y que no se llame a `findAll()`.

## Lo que queda para después

Los listados (`GET /api/productos`, `/api/ordenes-retiro`, `/api/ordenes-compra` y sobre
todo `/api/movimientos-fisicos`, que solo crece) devuelven todo sin paginar. Paginarlos
cambia el formato de respuesta y hay que hacerlo junto con el frontend; quedó anotado
en el `README.md` de esta carpeta.
