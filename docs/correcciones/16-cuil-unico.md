# 16 — CUIL único y con un solo formato

## Problema

1. **Sin restricción en la base.** `usuario.cuil` no era `UNIQUE`: la unicidad dependía
   solo de `UserService.create` (`existsByCuil`), así que dos altas simultáneas podían
   colarse. Además, con dos filas iguales, `findByCuil` (login y usuario de la sesión)
   falla porque espera un único resultado.
2. **Dos formatos para el mismo CUIL.** El DTO acepta `20-12345678-9` y `20123456789`.
   Como son textos distintos, `existsByCuil` no detectaba que eran la misma persona y
   una restricción `UNIQUE` tampoco lo habría hecho. Lo mismo en el login: había que
   escribirlo exactamente como se había cargado.

## Solución

- **Normalización** (`util/Cuil.normalizar`): cualquier CUIL con o sin guiones (y con
  espacios alrededor) se guarda y se busca como `XX-XXXXXXXX-X`. Se usa en:
  - `UserService.create` (antes de verificar duplicados y de guardar);
  - `UserService.findByCuil`;
  - `AuthController.login` (también como clave del contador de intentos fallidos, así no
    se puede esquivar el bloqueo cambiando el formato);
  - `CustomUserDetailsService` (el usuario puede escribirlo como quiera al loguearse).
- **Migración V10**:
  1. normaliza los CUIL existentes (saca espacios y agrega guiones a los de 11 dígitos);
  2. si después de normalizar hay repetidos, **se detiene** con un mensaje que los lista,
     por ejemplo
     `hay CUIL repetidos: 27-11111111-2 (ids 5, 6)`;
  3. agrega `CONSTRAINT uk_usuario_cuil UNIQUE (cuil)` y borra el índice simple de V6, que
     queda redundante.
- `User.cuil` declara `unique = true` (documentación; el schema lo maneja Flyway).
- Si dos altas simultáneas pasan el chequeo del service, la segunda la rechaza la base y
  el usuario recibe un 409 (ver 06).

## Si la migración se detiene por repetidos

La app no arranca hasta resolverlo. Con los ids del mensaje:

```sql
SELECT id_usuario, nombre, apellido, cuil, rol, fecha_baja FROM usuario WHERE id_usuario IN (5, 6);
```

y decidir a mano: dar de baja física el duplicado que no se usa (si no tiene órdenes ni
movimientos), o corregir el CUIL mal cargado. Flyway no marca la migración como aplicada
si falla, así que alcanza con volver a arrancar la app.

## Probado en PostgreSQL

Con datos de prueba: un CUIL sin guiones y con espacios se normalizó; un par
`27111111112` / `27-11111111-2` hizo fallar la migración con el mensaje de arriba; al
borrar uno, la migración pasó y un `INSERT` con un CUIL existente fue rechazado por
`uk_usuario_cuil`.

## CUIL duplicados reales (futuro)

Existen casos excepcionales en que ANSES asignó el mismo CUIL a dos personas. Por ahora
no se soportan (la base los rechaza). La propuesta para cuando haga falta: separar el
identificador de login del CUIL (columna `login` única que por defecto es el CUIL) y dejar
`cuil` con el dato real. Así un duplicado se resuelve con un login distinto, sin guardar un
CUIL inventado.

## Archivos

- `util/Cuil.java` (nuevo), `db/migration/V10__cuil_unico.sql`.
- `service/UserService.java`, `controller/AuthController.java`,
  `security/CustomUserDetailsService.java`, `model/User.java`.
- Tests: `CuilTest` (nuevo), `UserServiceTest` (sin guiones se guarda normalizado; el
  mismo CUIL en otro formato es duplicado), `CustomUserDetailsServiceTest` (login sin
  guiones).
- `AGENTS.md`.
