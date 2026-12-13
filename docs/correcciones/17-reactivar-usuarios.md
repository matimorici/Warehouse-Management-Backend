# 17 — Reactivar usuarios dados de baja

## Problema

La baja de usuarios es lógica (`fecha_baja`), pero no había forma de deshacerla. Si
alguien volvía a trabajar en el depósito:

- no se lo podía dar de alta de nuevo, porque su CUIL sigue ocupado por el usuario
  dado de baja (y ahora es `UNIQUE`, ver 16);
- la única salida era tocar la base a mano, sin dejar rastro.

## Solución

### Reactivar

`POST /api/usuarios/{id}/reactivar` (solo `ADMINISTRADOR`, como todo `/api/usuarios`):

1. busca el usuario (dado de baja o no; 404 si no existe);
2. si ya está activo → 400 `"El usuario ya está activo"`;
3. guarda en `usuario_reactivacion` la baja que se deshace (`fecha_baja_anterior`,
   `id_usuario_baja_anterior`) y quién y cuándo reactiva;
4. limpia `fecha_baja` e `id_usuario_baja` y devuelve el usuario.

El usuario vuelve con su mismo id, CUIL, rol y contraseña. Su historial (órdenes,
movimientos, actividad en reportes) queda unido, cosa que no pasaría con un usuario
nuevo.

### Alta con el CUIL de alguien dado de baja

`POST /api/usuarios` con un CUIL que pertenece a un usuario dado de baja ahora responde
**409** con lo necesario para ofrecer la reactivación:

```json
{
  "error": "Ya existe un usuario dado de baja con el CUIL 20-12345678-9. Se puede reactivar.",
  "codigo": "USUARIO_DADO_DE_BAJA",
  "idUsuario": 5
}
```

Si el CUIL es de un usuario **activo**, sigue siendo 400 ("Ya existe un usuario con ese
CUIL").

### Auditoría

Reactivar borra la baja de la fila del usuario, así que sin cambios desaparecería de
`GET /api/reportes/auditoria/bajas`. La consulta ahora también lee
`usuario_reactivacion`: esas bajas siguen apareciendo, con la descripción terminada en
`— reactivado el 2026-03-15 09:30`. Probado en PostgreSQL con el filtro `TODAS` y
`USUARIO`.

## Decisiones

- **Tabla de historial y no columnas en `usuario`**: un usuario se puede dar de baja y
  reactivar varias veces; columnas como `fecha_reactivacion` solo guardarían la última.
- **La contraseña no cambia**: el usuario reactivado entra con la que tenía. Hoy no hay
  forma de cambiarla desde la API; la idea es que el administrador le asigne una nueva
  (pendiente, anotado en el TODO).
- **Productos, proveedores y ubicaciones** se reactivan con el mismo patrón (ver 18).

## Archivos

- `db/migration/V11__reactivacion_de_usuarios.sql`.
- `model/UsuarioReactivacion.java`, `repository/UsuarioReactivacionRepository.java`.
- `exception/UsuarioDadoDeBajaException.java` y su handler.
- `service/UserService.java` (`reactivar`; el alta distingue activo/dado de baja),
  `controller/UserController.java`.
- `repository/ReportRepository.java`: auditoría de bajas con reactivaciones.
- Tests: `UserServiceTest` (reactivar, ya activo, inexistente, alta con CUIL de usuario
  dado de baja), `UserControllerTest` (200 y cuerpo del 409), `RoleAuthorizationTest`.
- `AGENTS.md`, `README.md`, `TODO.md`.
