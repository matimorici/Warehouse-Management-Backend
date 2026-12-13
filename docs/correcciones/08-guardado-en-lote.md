# 08 — Líneas de órdenes: guardado en lote y orden DELETE/INSERT

## Problema 1: cada línea costaba dos consultas

Las líneas (`linea_retiro`, `linea_compra`) tienen clave compuesta que asignamos
nosotros (`id_orden` + `id_producto`). Spring Data decide entre `persist` y `merge`
mirando si el id es `null`; acá nunca lo es, así que **cada `save(linea)` hacía un
`merge`**: un `SELECT` para ver si la fila existía y después el `INSERT`.

Una orden de 10 líneas: 10 `SELECT` + 10 `INSERT`, uno por viaje a la base.

### Solución

- `PickOrderLine` y `PurchaseOrderLine` implementan `Persistable`: un flag `@Transient`
  `nuevo` arranca en `true` y pasa a `false` con `@PostLoad`/`@PostPersist`. Spring Data
  pregunta `isNew()` y, para las líneas recién creadas, usa `persist` directo (sin
  `SELECT`).
- Los services arman la lista completa y llaman a `saveAll` una vez (helper
  `nuevasLineas`).
- `application.properties` activa el batching de Hibernate
  (`hibernate.jdbc.batch_size=50`, `order_inserts`, `order_updates`): los `INSERT`
  iguales viajan juntos en un solo pedido JDBC.

Resultado: 10 líneas = 1 viaje con 10 `INSERT`. El batching no aplica a `orden_retiro`
y `orden_compra` porque usan `IDENTITY` (Hibernate necesita el id generado de cada
fila en el momento), pero esas son una fila por orden.

> Se quitó `@AllArgsConstructor` de las dos entidades (no lo usaba nadie y habría
> incluido el flag interno). Las clases de id compuesto lo conservan.

## Problema 2: editar una orden que conserva un producto

`update` hacía `deleteAll(lineasViejas)` y después guardaba las nuevas. Hibernate no
ejecuta las operaciones en el orden en que se piden: al hacer *flush* manda primero
los `INSERT` y al final los `DELETE`. Si la orden editada conserva un producto (por
ejemplo, solo se cambia la cantidad), la línea nueva tiene la misma clave que la vieja
que todavía no se borró:

- con el `merge` de antes, Hibernate encontraba la entidad vieja marcada para borrar
  y fallaba ("deleted instance passed to merge" o similar);
- con `persist` habría violado la clave primaria.

Se probó después sobre PostgreSQL: en `main`, editar la cantidad de un producto que ya
estaba en la orden funcionaba, así que el primer caso no llegó a ser un bug. El `flush`
hace falta por el segundo, ya que ahora las líneas se guardan con `persist`.

### Solución

Después de `deleteAll` se llama a `flush()` del repositorio: los `DELETE` se ejecutan
en ese momento y recién después se insertan las líneas nuevas.
`PickOrderServiceTest.update_reversesOldLinesAndAppliesNewDeltas` verifica ese orden
con `InOrder` (`deleteAll` → `flush` → `saveAll`).

## Archivos

- `model/PickOrderLine.java`, `model/PurchaseOrderLine.java`: `Persistable`.
- `service/PickOrderService.java`, `service/PurchaseOrderService.java`: `saveAll`,
  `nuevasLineas` y `flush()` después de borrar.
- `application.properties`: batching.
- Tests: los `verify(...).save(argThat(...))` pasaron a capturar la lista de `saveAll`
  (helper `lineasGuardadas`).

## Cómo verificarlo a mano

1. Crear una orden de retiro con el producto 1 (cantidad 2).
2. `PUT /api/ordenes-retiro/{id}` con el mismo producto 1 y cantidad 3.
3. Debe responder 200 y el stock debe reflejar un retiro de 3. Con
   `spring.jpa.show-sql=true` se ve el `DELETE` antes del `INSERT`.
