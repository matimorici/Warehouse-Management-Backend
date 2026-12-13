# 02 — El usuario de retiros y movimientos sale de la sesión

## Problema

`POST /api/ordenes-retiro` recibía `idUsuario` en el body y `POST /api/movimientos-fisicos`
recibía `idUser`. El backend solo verificaba que ese usuario existiera y estuviera activo,
no que fuera **el que está logueado**. Cualquier operario podía registrar un retiro o un
movimiento a nombre de otro compañero.

Además de ser un problema de seguridad, rompe la trazabilidad y el reporte
`GET /api/reportes/operarios/actividad`, que cuenta la actividad de cada operario a
partir de esos ids.

## Solución

- `PickOrderService.create` y `PhysicalMovementService.create` toman el usuario con
  `currentUserProvider.requireCurrentUserId()`, el mismo componente que ya se usaba para
  registrar quién hace cada baja lógica. Se mantiene el chequeo de que el usuario esté
  activo (una sesión abierta antes de una baja sigue siendo válida hasta que vence; ver
  pendientes del TODO).
- `PickOrderService.update` ya no cambia el operario: editar las líneas de una orden no
  cambia quién la hizo. Se sacó el `save` de la orden, que ya no tenía nada que guardar.
- Se quitaron `idUsuario` de `PickOrderCreateDTO` e `idUser` de
  `PhysicalMovementCreateDTO`.

## Compatibilidad con el frontend

Los dos DTOs tienen `@JsonIgnoreProperties(ignoreUnknown = true)`: si Angular sigue
mandando `idUsuario`/`idUser`, el campo se ignora y el pedido funciona igual. Conviene
igual sacarlo del frontend para que no confunda. La respuesta no cambia: sigue
devolviendo `idUsuario`/`idUser` (ahora con el usuario de la sesión).

## Archivos

- `service/PickOrderService.java`, `service/PhysicalMovementService.java`.
- `dto/PickOrderCreateDTO.java`, `dto/PhysicalMovementCreateDTO.java`.
- Tests: `PickOrderServiceTest` (nuevos `create_usesSessionUserAsOperario` y
  `update_keepsOriginalOperario`), `PhysicalMovementServiceTest` (mock de
  `CurrentUserProvider`), `PhysicalMovementControllerTest` (se borró
  `create_missingIdUser_returns400`, que ya no aplica).
- `AGENTS.md`: tablas de endpoints y reglas de negocio actualizadas.
