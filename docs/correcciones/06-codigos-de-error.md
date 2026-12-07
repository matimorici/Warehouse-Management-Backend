# 06 — Códigos de error: 404, 409 y un 500 que no explota

## Problema

`GlobalExceptionHandler` tenía tres casos y todo lo demás caía en `RuntimeException → 500`:

1. **"No encontrado" devolvía 500.** Los services lanzaban
   `new RuntimeException("Producto no encontrado")`. Para el frontend un 500 significa
   "se rompió el servidor", no "ese id no existe". Además era inconsistente:
   `PhysicalMovementService` usaba `IllegalArgumentException` (400) para lo mismo.
2. **Errores de base con SQL adentro.** Cualquier `DataIntegrityViolationException`
   (UNIQUE, FK, CHECK) caía en el 500 genérico, que devolvía `e.getMessage()`: el
   cliente veía el SQL, nombres de tablas y de constraints.
3. **El handler genérico podía romperse.** `Map.of("error", e.getMessage())` lanza
   `NullPointerException` si el mensaje es `null` (por ejemplo `new RuntimeException()`),
   así que el propio manejador de errores fallaba.
4. **Nada se logueaba.** Un 500 no dejaba rastro en los logs del servidor.

## Solución

- Nueva `exception/NotFoundException` (extiende `RuntimeException`, así el código y los
  tests que esperaban `RuntimeException` siguen andando) → **404**.
  Todos los `"... no encontrado/a"` de los services pasaron a lanzarla, incluido
  `PhysicalMovementService`, que deja de ser la excepción a la regla.
- `DataIntegrityViolationException` → **409** con
  `"La operación entra en conflicto con datos existentes"`. El detalle queda en el log
  (`warn`).
- `RuntimeException` sigue en **500** y sigue devolviendo el mensaje (los services lo
  usan para mensajes de negocio pensados para el usuario, como "Stock disponible
  insuficiente"), pero ahora se loguea con stack trace y, si el mensaje es `null`,
  responde `"Error interno del servidor"`.

| Excepción | Antes | Ahora |
|-----------|-------|-------|
| `NotFoundException` ("X no encontrado") | 500 (400 en movimientos) | 404 |
| `DataIntegrityViolationException` | 500 con SQL | 409 genérico |
| `RuntimeException` sin mensaje | NPE dentro del handler | 500 genérico |

## Impacto en el frontend

Las pantallas que mostraban el error de un 500 al buscar algo inexistente ahora
reciben 404 con el mismo `{ "error": "..." }`. Si algún interceptor de Angular trata
distinto 404 y 500, revisarlo.

## Pendiente (no se tocó)

Varios errores de negocio siguen siendo `RuntimeException` → 500, por ejemplo
`"Stock disponible insuficiente"` o `"No se puede recibir una orden cancelada"`. Son
errores del cliente (400 o 409), no del servidor. Convertirlos uno por uno a
`IllegalArgumentException` (o a una `BusinessException` → 409) es el siguiente paso
natural; no se hizo acá para mantener el commit chico y no cambiar demasiados tests de
una vez.

## Archivos

- `exception/NotFoundException.java` (nuevo), `exception/GlobalExceptionHandler.java`.
- Services: `Product`, `PurchaseOrder`, `PickOrder`, `Proveedor`, `Location`,
  `SupplierRating`, `User`, `Barcode`, `PhysicalMovement`.
- Tests: `ProductControllerTest` (404, 409 y 500 sin mensaje),
  `PhysicalMovementServiceTest` (espera `NotFoundException`).
- `AGENTS.md`: sección "Error handling".
