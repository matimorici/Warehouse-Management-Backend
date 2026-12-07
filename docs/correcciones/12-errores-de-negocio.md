# 12 — Errores de negocio como 409 y 500 sin detalles internos

## Problema

Después de 06 quedaban errores de negocio lanzados como `RuntimeException` genérica,
que el handler mandaba como **500**:

- `"Stock disponible insuficiente para producto X"`
- `"Stock pendiente insuficiente para producto X"`
- `"No se puede recibir una orden cancelada"`

No son fallas del servidor: el pedido es válido, pero choca con el estado actual de los
datos. Además, como el handler genérico tenía que devolver el mensaje para que estos
casos se vieran en el frontend, **cualquier** `RuntimeException` inesperada (un
`NullPointerException`, un error de librería) también le mostraba su mensaje interno
al cliente.

## Solución

- Nueva `exception/ConflictException` → **409 Conflict**, con el mensaje de negocio.
  La usan los tres casos de arriba.
- Con todos los errores de negocio tipados, el handler genérico de `RuntimeException`
  ya no devuelve el mensaje: responde `"Error interno del servidor"` y el detalle queda
  solo en el log (`log.error` con stack trace).

Convención que queda en `AGENTS.md`:

| Excepción | Código | Cuándo |
|-----------|--------|--------|
| `IllegalArgumentException` | 400 | El pedido está mal (datos inválidos, regla de negocio sobre lo enviado) |
| `NotFoundException` | 404 | El recurso no existe o está dado de baja |
| `ConflictException` | 409 | El pedido choca con el estado actual (stock, estado de la orden) |
| `DataIntegrityViolationException` | 409 | La base rechazó la operación (mensaje genérico) |
| `RuntimeException` | 500 | Cualquier otra cosa: mensaje genérico, detalle al log |

## Impacto en el frontend

"Stock insuficiente" ahora llega como **409** (antes 500) con el mismo
`{ "error": "..." }`. Si algún interceptor mostraba el mensaje solo para ciertos
códigos, agregar 409.

## Archivos

- `exception/ConflictException.java` (nuevo), `exception/GlobalExceptionHandler.java`.
- `service/ProductService.java`, `service/PurchaseOrderService.java`.
- Tests: `ProductServiceTest` y `PurchaseOrderServiceTest` esperan `ConflictException`;
  `ProductControllerTest` cubre 409 con mensaje y 500 sin detalle interno.
- `AGENTS.md`, `06-codigos-de-error.md`.
