# TODO — Backlog for agents

Actionable items noticed while working on this codebase. Keep this up to date as items are fixed. The full "Known issues" reference list lives in `AGENTS.md`; this file tracks the work to do about them, in priority order.

## Seguridad/autenticación — DELEGADA (a cargo de otro integrante)

Delegada a otro integrante del grupo — **no implementarla acá**. Plan acordado: **SESSIONS (HttpSession), NO JWT**.

0. [X] **Preparación del terreno**
    - [X] Convertir `User.rol` de `String` a `enum Role { OPERARIO, ADMINISTRADOR }` con `@Enumerated(EnumType.STRING)`. No requiere migración de Flyway nueva: la columna sigue guardando el mismo texto (`"OPERARIO"`/`"ADMINISTRADOR"`), solo cambia cómo lo lee el código Java.
    - [X] Clasificar todos los endpoints por rol (ver tabla más abajo).
    - [X] (Opcional, no bloquea el resto) mover credenciales de `application.properties` a variables de entorno (`${DB_USERNAME}`/`${DB_PASSWORD}`); los valores locales quedan en el `application-local.properties` ignorado — mismo ítem que el punto 9 de "High priority" en este archivo.
1. [X] **`UserDetailsService`**: implementar sobre `UserRepository.findByCuil` → `UserDetails` con `username = cuil`, `password = contrasena` (ya es hash BCrypt), `authorities = ROLE_{rol}` (`OPERARIO` → `ROLE_OPERARIO`, `ADMINISTRADOR` → `ROLE_ADMINISTRADOR`).
2. [X] **`DaoAuthenticationProvider`**: configurar con el bean `BCryptPasswordEncoder` ya existente en `SecurityConfig`, más el `UserDetailsService` del punto anterior. Exponer el bean `AuthenticationManager` (`AuthenticationConfiguration.getAuthenticationManager()`).
3. [X] **Login con sesión** (reemplazar la lógica actual de `AuthController`): autenticar con `AuthenticationManager.authenticate()` y persistir el `SecurityContext` en la `HttpSession` vía `HttpSessionSecurityContextRepository`. Tras el login, el frontend recibe la cookie de sesión (`JSESSIONID`).
    - [X] Protección contra session fixation: `sessionFixation().changeSessionId()` (default de Spring, dejarlo explícito en la config).
    - [X] Definir y configurar timeout de sesión (`server.servlet.session.timeout`).
4. [X] **Logout**: endpoint `POST /api/auth/logout` que invalide la sesión (`SecurityContextLogoutHandler`, `invalidateHttpSession = true`).
5. [X] **CSRF**: re-habilitar (hoy está `csrf.disable()`). Usar `CookieCsrfTokenRepository.withHttpOnlyFalse()` para que Angular (localhost:4200) lea la cookie `XSRF-TOKEN` y la envíe en el header `X-XSRF-TOKEN`.  Ampliado después de probar el flujo real: sin cambios, la cookie no se emitía en el primer pedido (el token se carga de forma perezosa) y el token crudo que reenvía una SPA no se aceptaba con el manejador por defecto. Se agregaron `CsrfCookieFilter` (fuerza la emisión de la cookie) y `SpaCsrfTokenRequestHandler` (acepta el valor crudo del header), con tests del flujo real en `CsrfFlowTest`.
6. [X] **Autorización por rol**: reemplazar el `permitAll()` masivo actual de `SecurityConfig` por reglas `hasRole('ADMINISTRADOR')` / `hasAnyRole('OPERARIO','ADMINISTRADOR')` según la tabla de rutas de la Fase 0. Cerrar con `anyRequest().authenticated()` al final, para que cualquier endpoint nuevo que se agregue después quede protegido por default.
7. [X] **Endurecimiento adicional** (independientes entre sí, se pueden hacer en cualquier orden o en paralelo con el punto 8):
    - [X] Rate limiting / bloqueo tras intentos fallidos de login (prioridad alta de este grupo — es el único que tapa un agujero real, no solo prolijidad).
    - [X] Revisar headers de seguridad HTTP que Spring Security ya deja activos por default.
    - [X] Cookie `Secure` en `JSESSIONID` — **NO activar directo en `application.properties`**, va controlado por `Spring Profiles` (`application-dev.properties` = `false`, `application-prod.properties` = `true`), porque en `http://localhost` rompe el login si se activa a mano.
    - [X] Centralizar CORS (sacar `` hardcodeado de cada controller, mover a config global leyendo el origen desde `application.properties`/env var).
    - [x] Logging de eventos de seguridad (login OK/fallido, logout, accesos rechazados).
8. [ ] **Testing de seguridad end-to-end**: `@SpringBootTest` + `MockMvc` (con `spring-security-test`, ya en `pom.xml`) cubriendo login válido/inválido/CUIL inexistente, logout, CSRF (sin token / token no coincide / token OK), y matriz de autorización por rol (un caso por categoría de la tabla, más 401 sin login vs. 403 con login pero sin permiso).
   - [X] Matriz de autorización por rol: `RoleAuthorizationTest` (27 casos parametrizados: método, ruta, rol, permitido). Cubre `/api/usuarios`, `/api/proveedores` (lectura vs escritura), el resto de las rutas de negocio, el pedido anónimo y que una ruta inexistente exija autenticación (el cierre `anyRequest().authenticated()`). Se comprobó que detecta una regla rota.  Flujo de sesión: `SessionFlowTest` recorre login, uso de la sesión en una ruta protegida, rechazo sin sesión y logout que invalida la sesión (límite: `MockMvc` no maneja cookies reales, así que no prueba el `JSESSIONID`). Vencimiento del bloqueo: cubierto en `LoginAttemptServiceTest`. Pendiente del ítem 8: la base de datos de test (Testcontainers).
   - [ ] Base de datos de test: **decisión — Testcontainers** (Postgres real en contenedor Docker, se destruye al terminar), no H2 (motor distinto a producción, riesgo de tests que pasan en H2 pero no reflejan el comportamiento real) ni Postgres local compartido (ensucia datos de desarrollo, no reproducible para el resto del equipo). Mismo ítem que el punto 8 de "High priority" más abajo en este archivo — si se resuelve ahí primero, reusar esa infraestructura acá.
9. [ ] **Frontend** (cuando el equipo arranque esa etapa, no bloquea nada del backend): Angular con `withCredentials: true` (para que el navegador adjunte `JSESSIONID` y `XSRF-TOKEN`). Para el CSRF, el backend ya emite la cookie `XSRF-TOKEN` en el primer pedido y acepta su valor crudo en el header `X-XSRF-TOKEN`. Atención: según recuerdo, el interceptor de XSRF de Angular (`HttpClientXsrfModule`) solo actúa sobre URLs **relativas**; si el frontend llama al backend con URL absoluta (`http://localhost:8080/...`) hay que usar un proxy de desarrollo (`proxy.conf.json`) o un interceptor propio que copie la cookie al header. A confirmar por quien arme el frontend.

## High priority

1. [X] **`POST /api/usuarios/login` is unreachable** (AGENTS.md bug #13). `SecurityConfig` permits `/api/usuarios` (exact path) but not `/api/usuarios/login`, so login fell into `anyRequest().authenticated()` → 403.
   - **What I did:** the duplicate `/api/usuarios/login` endpoint was removed in item 5 (dedupe); login goes through the permitted `POST /api/auth/login`. Session-based authentication was implemented later (see AGENTS.md Security); the old note about a pending auth mechanism is obsolete.
2. [X] **`codigo_interno_seq` missing from `wms_schema.sql`** (AGENTS.md bug #14). `ProductRepository.obtenerSiguienteSecuencia()` runs `nextval('codigo_interno_seq')`, but the old schema script never created the sequence.
   - **What I did:** the sequence was added to the legacy `wms_schema.sql` and later to `V1__create_schema.sql`; `V2__ensure_codigo_interno_seq.sql` repairs old baselined DBs.
   - **Superseded by Flyway:** the source of truth is `src/main/resources/db/migration/`, not `wms_schema.sql`. Do not hand-run the old script or apply SQL manually; migrations run at startup.
   - Verify: start the app and `POST /api/productos` with blank `codigoBarras` → 201 with `codigoBarras: "INT-000001"`. Real-DB integration coverage is still pending (see Test infrastructure note).
3. [X] **Orphan Stock rows on product delete** (AGENTS.md bug #1). The original physical delete removed the `Product` but left the `Stock` row behind.
   - **What I did (superseded by 1B):** product deletion is now logical; `ProductService.deleteById` sets `fechaBaja`/`idUsuarioBaja` and preserves the `Stock` row. The old physical-delete path no longer exists; see AGENTS.md business logic.
4. [X] **No global exception handler** (AGENTS.md bug #7). No `@ControllerAdvice`. `IllegalArgumentException` (duplicate CUIL/CUIT/barcode) and `RuntimeException` ("X no encontrado") both surface as raw 500s.
   - **What I did:** added `exception/GlobalExceptionHandler` (`@ControllerAdvice`) mapping `InvalidCredentialsException` → 401, `IllegalArgumentException` → 400, `RuntimeException` → 500, all as `{ "error": message }`. Removed the redundant try/catch in both login controllers so 401s come from the advice. Added `ProductControllerTest` cases `create_duplicateBarcode_returns400` and `create_productNotFound_returns500`. Validation failures keep Spring's default 400 structure.

## Medium priority

5. [X] **Duplicate login endpoints** (AGENTS.md bug #2). `AuthController` and `UserController.login` are identical. Pick one canonical URL and remove the other.
   - **What I did:** kept `AuthController` (`POST /api/auth/login`, already permitted in `SecurityConfig`) as the single login endpoint and removed `UserController.login` (`POST /api/usuarios/login`) plus its `LoginRequestDTO` import. Deleted the obsolete `UserControllerTest.login_requiresAuthentication` test. This also resolves TODO item 1 / bug #13. **Frontend note:** if the Angular app calls `/api/usuarios/login`, update it to `/api/auth/login`.
6. [X] **N+1 query in `ProductService.findAll`** (AGENTS.md bug #3). Per-product `stockRepository.findById`. Fix with `JOIN FETCH` or `@EntityGraph` on `ProductRepository`.
   - **What I did:** replaced the per-product `stockRepository.findById` with a single `stockRepository.findAll()` mapped by `idProducto` (no Product↔Stock JPA association exists, so an `@EntityGraph` can't fetch Stock). The list endpoint now runs exactly 2 queries (all products + all stock) instead of 1 + N. Updated `ProductServiceTest.findAll_includesStock` to stub `stockRepository.findAll()` and assert `findById` is never called.
7. [X] **`PickOrderService.update` stale-data risk** (AGENTS.md bug #11). Lines are fetched twice after stock reversal; the second fetch may return stale rows. Fix by reusing the first fetch (e.g. `pickOrderLineRepository.deleteAll(oldLines)`) instead of re-querying.
   - **What I did:** `update` and `deleteById` now reuse the already-fetched line list and delete it with `pickOrderLineRepository.deleteAll(lines)` instead of calling `findByIdOrdenRetiro` a second time. Updated `PickOrderServiceTest.update_reversesOldLinesAndAppliesNewDeltas` and `deleteById_revertsStockAndDeletesLinesAndOrder` accordingly.
8. **No test DB** (AGENTS.md bug #12). The kept `WmsApplicationTests.contextLoads()` still hits real PostgreSQL — running the full `./mvnw test` requires a live DB, while the new service/controller tests are DB-free. Auth flow is implemented (see AGENTS.md Security), so only the test DB remains. Swap `contextLoads()` to Testcontainers `@ServiceConnection` (Docker is available) or a test profile so the whole suite runs without local PG.
9. [X] **DB credentials** in `application.properties` (user `postgres` / password `12345`). **Fixed:** the datasource uses `${DB_USERNAME}`/`${DB_PASSWORD}`; local values live in the ignored `application-local.properties`, and CI supplies its own env vars.

## Admin dashboards and reports (planned)

Build read-only reporting endpoints for the admin UI from the existing product, stock, order, supplier-rating, physical-movement, and user data. Keep reports aggregate-oriented, filterable by date where applicable, and avoid exposing passwords, password hashes, or unnecessary personal data. Agree on date boundaries/time zone and pagination for detail reports before implementing them.

1. [ ] **Inventory overview**: total active products, total available and pending units, products out of stock, and configurable low-stock list (threshold supplied by the caller or configured centrally). Include product identifiers/names and current quantities; allow sorting and pagination for the low-stock list.
2. [ ] **Order operations report**: pick and purchase order counts by status and date range, quantities by product, and aging pending orders. Make clear that canceled/received states and timestamps follow the existing order model; support date filtering and paginated order details.
3. [ ] **Stock movement report**: units received, picked, and physically relocated over a date range, with product and location breakdowns where the recorded data supports them. Distinguish order-driven stock adjustments from `PhysicalMovement` records rather than implying they are one complete ledger.
4. [ ] **Supplier performance report**: ratings per supplier (delivery time, delivery method, price/quality), rating count and averages, plus purchase-order activity. Handle missing ratings as “no data,” not as a zero score.
5. [ ] **Admin summary endpoint and access rules**: provide a compact dashboard summary and separate report endpoints as needed; restrict all admin-only summaries/reports to `ADMINISTRADOR`, update `SecurityConfig` and `RoleAuthorizationTest`, and document response fields, filters, and calculation definitions in README.
6. [ ] **Report verification**: cover date boundaries, empty datasets, aggregates against known fixtures, pagination/sorting, and admin-vs-operario authorization once the reporting endpoints are implemented.

## Low priority / cleanup

10. [X] **Unused repository methods**: `UserRepository.findByRol`, `ProductRepository.findByCodigoBarras`, `PickOrderLineRepository.findByIdProducto`, `PickOrderRepository.findByIdUsuario` — no callers. Remove or implement features that use them.
    - **What I did:** deleted all four methods plus the now-unused `java.util.List`/`java.util.Optional` imports. Kept `findByCuil`/`existsByCuil` (used by `UserService.login`/`create`).
11. [X] **Dead code** (AGENTS.md bug #6): commented-out `@OneToMany` in `User.java` referencing non-existent `Move` / `PickUpOrder` entities. Also `AuthController`/`UserController`/`ProductController` have Spanish inline comments — decide whether to keep.
    - **What I did:** removed the commented-out `@OneToMany` blocks and stale header comments from `User.java`; removed redundant/stale inline comments from `AuthController` (`} //constructor`, "delega el manejo de errores al @ControllerAdvice") and `ProductController` ("El service ahora devuelve directamente el DTO limpio..."). Kept meaningful comments (repository naming conventions, SecurityConfig rationale).
12. [X] **Empty `Validations` class** (AGENTS.md bug #5): placeholder with no methods. Fill it or delete it.
    - **What I did:** deleted `util/Validations.java` (no callers) and removed the empty `util` package.
13. [X] **Unused deps** (AGENTS.md bug #8): `h2` and `mysql-connector-j` in `pom.xml` — only PostgreSQL is used.
    - **What I did:** removed both dependencies from `pom.xml`. Note: if item 8 ends up using an H2 test profile (instead of Testcontainers), `h2` must be re-added then.
14. [X] **ZXing declared but unused**: `com.google.zxing` 3.5.3 is in `pom.xml` (barcode generation) — no code references it yet. — **What I did:** added `BarcodeService` (renders the product's `codigoBarras` as a CODE_128 PNG, 300x120, black-on-white) and the `GET /api/productos/{id}/barcode` endpoint on `ProductController`; the `core` + `javase` deps are now in use.
15. [X] **Schema/entity drift to verify**: `Product.descripcionProducto` is `nullable = false` in the entity but nullable in `wms_schema.sql`; `User.cuil` has no `length` on the column (schema uses `VARCHAR(20)`). Harmless under `ddl-auto=validate` today, but worth aligning.
    - **What I did:** aligned the entities to the schema — `Product.descripcionProducto` no longer declares `nullable = false`, and `User.cuil` now declares `length = 20`. No DB change needed.
16. [X] **Validation gap in `PickOrderCreateDTO`**: `lineasRetiro` is `@NotNull` only, so an empty `[]` passes validation despite the message "La orden debe tener al menos una línea". Add `@Size(min = 1)` if that rule is intended.
    - **What I did:** added `@Size(min = 1, message = "La orden debe tener al menos una línea")` to `lineasRetiro` and added `PickOrderControllerTest.create_emptyLineas_returns400`.
17. [X] **`PickOrder` has no JPA FK to `User`** (AGENTS.md bug #4): `idUsuario` is a raw `Long`. Schema does have the FK, so this is entity-level only.
    - **What I did (intentional, not fixed):** kept the raw `Long` and documented the decision in `PickOrder.java`. **Possible conflict:** without a JPA relation there is no entity-level referential integrity (only the DB FK guarantees it); mapping it would force lazy-loading the `User` when building responses, which conflicts with `open-in-view=false` and would ripple into `PickOrderResponseDTO`/`PickOrderService`. Revisit if a user fetch is ever needed in order responses.

## Test infrastructure (new, from the testing pass)

- Service unit tests + `@WebMvcTest` controller tests added under `src/test/java/big_three/wms/`. They run without a DB.
- `@WebMvcTest` tests `@Import(SecurityConfig.class)` explicitly and use `@MockitoBean` (Boot 4 — `@MockBean` is deprecated).
- Schema now creates `codigo_interno_seq` (item 2). Pending integration coverage for internal barcode generation and the real stock flow — add once the suite runs against a DB (item 8 Testcontainers work).

## Migrations (Flyway, new)

- [X] **Adopted Flyway for schema management.** Added `flyway-core` + `flyway-database-postgresql` to `pom.xml`; moved the schema into `src/main/resources/db/migration/V1__create_schema.sql` (original `wms_schema.sql` kept read-only at `db/wms_schema.sql`); set `spring.flyway.baseline-on-migrate=true` so existing dev DBs baseline as V1 without data loss. `ddl-auto=validate` stays as a safety net. This supersedes the manual "how to apply" steps of items 2/14 and the old destructive full-recreate script. Work rules for agents: never edit an applied migration — add `V<n+1>__<desc>.sql` for new schema changes; schema changes must land as migrations, not by hand.

- [X] **Baseline/sequence gap closed (review point 1).** `baseline-on-migrate=true` with default `baselineVersion=1` marks pre-existing DBs as "V1 applied", so V1 is skipped on them. The one known drift: DBs created before `codigo_interno_seq` existed (items 2/14) would never get the sequence and would blow up at runtime on `nextval('codigo_interno_seq')`. Fix: added `V2__ensure_codigo_interno_seq.sql` (`CREATE SEQUENCE IF NOT EXISTS codigo_interno_seq;`) — no-op on fresh DBs (V1 already created it), repairs old baselined DBs automatically. No manual SQL needed for the team. Caveat documented: DBs predating the UUID→BIGINT PK rework are incompatible → recreate fresh (Hibernate `validate` would fail loudly there anyway). Verify on an old DB: boot, then `SELECT * FROM pg_sequences WHERE sequencename = 'codigo_interno_seq'` → 1 row.
  - **PENDING (manual, one teammate):** because V2 is a no-op on fresh DBs, the real logic has only been exercised by construction, not by an actual run. `scripts/verify-v2-repair.sh` automates the whole check (scratch DB with the old schema minus the sequence → boot the app → assert sequence + seed + Hibernate validate). A teammate must run it and see `PASÓ` before considering this fully closed. See AGENTS.md work rules.

- [X] **Seed admin migration (review point 5).** Added `V3__seed_admin_user.sql` inserting the default admin — CUIL `20-00000000-1`, password `Admin1234` (BCrypt hash `$2a$10$c0AJ/n5exC8DOpGCN3kdse.NfC08cFrUL0CmVw0MKSPhvAKcGWI.C`, verified with `BCryptPasswordEncoder.matches`), rol `ADMINISTRADOR`. Guarded with `WHERE NOT EXISTS` (no UNIQUE constraint on `usuario.cuil` at DB level). Every fresh clone now has a working login via `POST /api/auth/login`. Credentials documented in README.

- [X] **Unmapped tables documented in V1 (review point 2).** V1 originally documented `ubicacion`, `valoracion_proveedor`, `movimiento_fisico` as having no JPA entities yet. **Update:** all of them now have entities (`Location`, `SupplierRating`, `PhysicalMovement`), and `orden_compra`/`linea_compra` have `PurchaseOrder`/`PurchaseOrderLine`; no table is left unmapped. The V1 inline comment remains stale because applied migrations are immutable (checksum guard).

- [X] **Docs for the review points (3 & 4).** (3) The old `stock` FK `ON DELETE CASCADE` note referred to the former physical delete; product deletion is now logical (1B), so that manual delete path no longer exists. (4) README migrations section notes Flyway Community has no auto-rollback; recovery is a compensating `V<n+1>`.

## Revisión de lógica y rendimiento (diciembre 2026)

- [X] Correcciones 01–09 en `docs/correcciones/` (stock atómico, usuario de la sesión, bajas de producto, edición de órdenes, productos repetidos, códigos de error, índices V6, guardado en lote, config).
- [ ] Correr `./mvnw test` y las pruebas manuales de 01 y 08 (los cambios se escribieron sin poder compilar).
- [X] Significado de `cantidad_pendiente`: unidades pedidas a proveedores y no recibidas (`docs/correcciones/10-cantidad-pendiente.md`, migración V7).
- [X] Decisiones: los operarios pueden sobrescribir el stock disponible; proveedor validado en órdenes de compra con proveedores adicionales (13); errores de negocio 409 (12); paginación de movimientos físicos (14).
- [ ] `UNIQUE` en `usuario.cuil` tras verificar duplicados.
- [X] Caché de reportes por período con vistas materializadas + `@Scheduled` (`docs/correcciones/15-cache-de-reportes.md`, V9).

## Baja lógica y reportes (feature en curso)

- [X] **1A — Migración V5, usuario actual y baja lógica de órdenes.**
  - [X] `V5__soft_delete_and_traceability.sql`: `fecha_baja` + `id_usuario_baja` + `chk_<tabla>_baja` en `usuario`, `producto`, `proveedor`, `ubicacion`, `orden_compra` y `orden_retiro` (en `usuario` se reutiliza el `fecha_baja` de V4). Agrega `orden_compra.fecha_recepcion` sin backfill. Documenta en el SQL por qué `valoracion_proveedor`, `linea_compra`, `linea_retiro`, `movimiento_fisico` y `stock` no llevan baja lógica.
  - [X] `CurrentUserProvider.requireCurrentUserId()` + test unitario (usuario válido, sin autenticación, anónimo, CUIL inexistente).
  - [X] `PurchaseOrder`: `receivedDateTime`/`deletedDateTime`/`idDeletedByUser`; `PickOrder`: `fechaBaja`/`idUsuarioBaja`.
  - [X] `PurchaseOrderService` y `PickOrderService`: `deleteById` es baja lógica (revierte stock si corresponde, setea fecha y usuario de baja, guarda; no borra líneas ni orden). Listados con `findByDeletedDateTimeIsNull()` / `findByFechaBajaIsNull()`; `findById`/`update`/`receive` tratan las bajas como inexistentes. `receive` setea `receivedDateTime`; `update` no lo modifica.
  - [X] `PurchaseOrderResponseDTO.receptionDateTime` + tests de services y controller actualizados.
  - [X] Verificado con `./mvnw test` (236 tests) y arranque contra PostgreSQL local: Flyway aplicó V5 y Hibernate validó el schema.
  - Consecuencia documentada en README: las órdenes dadas de baja conservan sus líneas, así que un producto o proveedor referenciado por ellas no se puede borrar físicamente (FK sin cascade) hasta que 1B los pase a baja lógica.
- [X] **1B — Baja lógica de usuario, producto, proveedor y ubicación.**
  - [X] Refactor de `usuario.fecha_baja`: se reutiliza la columna creada en V4 y se mapea junto con `id_usuario_baja` (V5). No se agregó una migración nueva ni se duplicó la columna.
  - [X] `User`, `Product` y `Proveedor`: `fechaBaja`/`idUsuarioBaja`; `Location`: `deletedDateTime`/`idDeletedByUser`.
  - [X] `UserService`: baja lógica con `idUsuarioBaja`; no auto-baja; no baja del último `ADMINISTRADOR` activo; listados/búsquedas solo activos; `existsByCuil` sigue global; mensaje de duplicado aclara que puede estar dado de baja.
  - [X] `CustomUserDetailsService`: carga por CUIL y marca `.disabled(true)` si `fechaBaja != null`; el login falla por el camino genérico y cuenta como intento fallido.
  - [X] `ProductService`: baja lógica solo con `cantidadDisponible == 0` (sin fila de stock = 0), sin borrar `Stock`; listados/búsquedas/stock/ajustes tratan al producto dado de baja como inexistente; código de barras único global.
  - [X] `ProveedorService`: baja lógica solo sin productos activos ni órdenes de compra `PENDIENTE` activas; listados/búsquedas/actualización solo activos; productos, órdenes y valoraciones exigen proveedor activo; CUIT único global.
  - [X] `LocationService`: baja lógica solo si ningún producto activo está actualmente en la ubicación (query nativa sobre el último `movimiento_fisico`); listados/búsquedas/actualización solo activos; movimientos físicos exigen ubicaciones activas.
  - [X] `PickOrderService`, `PurchaseOrderService`, `PhysicalMovementService`, `SupplierRatingService` y `BarcodeService`: chequeos de recurso activo y mensajes existentes.
  - [X] Tests de services/controllers/seguridad y documentación (`AGENTS.md`, `README.md`).
- [ ] **Pendientes de baja lógica (post-1B).**
  - [X] Reactivación de usuarios: `POST /api/usuarios/{id}/reactivar` con historial en `usuario_reactivacion` (`docs/correcciones/17-reactivar-usuarios.md`). Productos, proveedores y ubicaciones: mismo patrón (`docs/correcciones/18-reactivar-productos-proveedores-ubicaciones.md`).
  - [ ] Sesiones abiertas: una sesión iniciada antes de la baja sigue válida hasta expirar (90 min); evaluar invalidación explícita de sesiones al dar de baja un usuario.
  - [X] Auditoría de bajas: `GET /api/reportes/auditoria/bajas` (prompt 5) consulta las bajas de las seis tablas. Sigue sin haber historial de creación/modificación ni de cambios posteriores a la baja.
- [X] **2 — Reportes de inventario (prompt 2).**
  - [X] `ReportController` (`/api/reportes`, solo `GET`), `ReportService`, `ReportRepository` (`Repository<Product, Long>`) y DTOs en `dto/report/`.
  - [X] 4.1 `GET /api/reportes/stock-bajo?umbral=10` (default resuelto en el service; negativo → `IllegalArgumentException`), 4.2 `GET /api/reportes/stock-por-proveedor`, 4.3 `GET /api/reportes/productos/ubicacion-actual?soloSinUbicar=false` (`LEFT JOIN LATERAL`), 4.4 `GET /api/reportes/ubicaciones/ocupacion` (CTE con `DISTINCT ON`).
  - [X] JPQL con constructor expression / SQL nativo con proyecciones de interfaz; `COALESCE` para stock 0; orden determinista; sin N+1.
  - [X] Seguridad: `/api/reportes/**` → `hasRole("ADMINISTRADOR")` antes de `anyRequest()`. `RoleAuthorizationTest` con `@MockitoBean ReportService` y tres filas por endpoint (`ADMINISTRADOR`/`OPERARIO`/`ANONIMO`).
  - [X] Punto 5 verificado: `umbral=abc` devolvía 500; se agregó un handler específico para `MethodArgumentTypeMismatchException` → 400 con el nombre del parámetro (`"El parámetro 'umbral' tiene un valor inválido"`) y su test.
  - [X] Tests: `ReportServiceTest` (mapeo, default/negativo, `soloSinUbicar`) y `ReportControllerTest` (200/jsonPath, 400 de negocio, 400 de tipo). Suite completa: 298 tests.
  - [X] Verificación contra PostgreSQL real usando una base scratch (`wms_report_test`, JDBC): 4.1 default y `umbral=0`; 4.2 proveedor sin productos; 4.3 producto sin fila de stock, producto jamás movido, último movimiento y ubicación dada de baja; 4.4 ubicación vacía; producto/proveedor/ubicación dados de baja excluidos. También se probaron los cuatro endpoints con una sesión real de `ADMINISTRADOR`; `OPERARIO` y anónimo reciben 403.
  - [X] Documentación: README (sección "Reportes", limitaciones de 4.2 y 4.4) y AGENTS.md (estructura, convenciones de consultas, criterio de bajas y reglas de tests/seguridad).
- [X] **3 — Reportes históricos por período (prompt 3).**
  - [X] `service/ReportPeriod`: record compartido con factory `of(LocalDate, LocalDate)`; defaults `1970-01-01` / `9999-01-01` exclusivo, `to` se traduce al inicio del día siguiente y `from > to` lanza `IllegalArgumentException("La fecha 'from' no puede ser posterior a 'to'")`. Las queries reciben siempre `fecha_hora >= :from AND fecha_hora < :toExclusive`, nunca `null`.
  - [X] 2.1 `GET /api/reportes/productos/mas-retirados?from&to&limit=10`: órdenes activas, incluye productos dados de baja con `activo`, `limit` 1–100 (fuera de rango → `IllegalArgumentException`). SQL nativo con `LIMIT`.
  - [X] 2.2 `GET /api/reportes/productos/sin-rotacion?from&to&soloConStock=true`: productos activos sin retiros activos en el período; `soloConStock` default true; `ultimoRetiro` sin limitar por período. JPQL con `NOT EXISTS` + subconsulta `MAX`.
  - [X] 2.3 `GET /api/reportes/retiros/por-periodo?from&to&agrupacion=DIA`: `agrupacion` como `String`, validada y traducida a `day`/`week`/`month` para `date_trunc` nativo. `SEMANA` ISO (lunes). Solo buckets con datos.
  - [X] 2.4 `GET /api/reportes/operarios/actividad?from&to`: todos los usuarios (sin actividad con ceros, dados de baja con `activo=false`); retiros y movimientos en agregados separados combinados por `idUsuario` en el service; orden por actividad total, apellido y nombre; sin hash de contraseña.
  - [X] Seguridad: `/api/reportes/**` → `ADMINISTRADOR`; 12 filas nuevas en `RoleAuthorizationTest` (4 endpoints × 3 roles).
  - [X] Tests: `ReportPeriodTest` (6), `ReportServiceTest` (20), `ReportControllerTest` (18) y `RoleAuthorizationTest` (51 filas), todos en verde.
  - [X] Verificación contra PostgreSQL real con una base scratch (`wms_report3_test`, JDBC + HTTP con sesión `ADMINISTRADOR`): arranque con perfil `local` (Hibernate validó los JPQL), orden dada de baja excluida, producto dado de baja con retiros en `mas-retirados` con `activo=false` y fuera de `sin-rotacion`, producto jamás retirado, producto con retiro solo en orden dada de baja, producto con retiro fuera del período (`ultimoRetiro` conservado), usuario sin actividad, usuario dado de baja con actividad, bordes de día (23:59 del `to` incluido; 00:00 del día siguiente excluido), buckets múltiples DIA/SEMANA/MES, `limit=1`, `soloConStock=false`, y los 400 de fecha inválida, `limit` fuera de rango, agrupación inválida y `from > to`. También se comprobó `403` para anónimo y para una sesión `OPERARIO`.
  - [X] Documentación: README (endpoints, período, criterio de bajas, SEMANA ISO) y AGENTS.md (`ReportPeriod`, convenciones, criterio de bajas, tests).
  - [ ] **No verificado / limitaciones:** la combinación "solo retiros" y "solo movimientos" se cubrió con tests unitarios, pero en la base scratch los usuarios tenían ambos tipos de actividad; no se probó con una base en otra zona horaria (el schema usa `TIMESTAMP` sin zona y `LocalDateTime`); no se probó un producto sin fila de `stock` en `sin-rotacion` (sí se usa `COALESCE` y prompt 2 lo cubrió en `stock-bajo`).
- [X] **4 — Reportes de compras y proveedores (prompt 4).**
  - [X] 1.1 `GET /api/reportes/ordenes-compra/resumen?from&to`: una fila por proveedor activo más los dados de baja con órdenes en el período; período por `orden_compra.fecha_hora`; órdenes dadas de baja excluidas; `COUNT(DISTINCT ...) FILTER` por estado; `unidadesPedidas` (`PENDIENTE`+`RECIBIDA`) y `unidadesRecibidas` (`RECIBIDA`) desde `linea_compra`; orden por unidades y razón social. `ordenesCanceladas` queda en 0 hasta que exista endpoint de cancelación.
  - [X] 1.2 `GET /api/reportes/proveedores/ranking?from&to`: activos siempre y dados de baja solo con valoraciones u órdenes recibidas en el período; valoraciones por `fecha_hora`; órdenes recibidas y `promedioDiasRecepcion` (2 decimales) por `fecha_recepcion`; `recibidasSinFecha` sin filtro de período; tres agregados separados combinados por `idProveedor`; orden por días (nulls al final), valoraciones y razón social. `relacion_precio_calidad` no se agrega.
  - [X] Seguridad: 6 filas nuevas en `RoleAuthorizationTest` (2 endpoints × 3 roles).
  - [X] Tests: `ReportServiceTest` (24), `ReportControllerTest` (24) y `RoleAuthorizationTest` (57 filas), incluidos combinación por proveedor, `activo`, nulls, redondeo, 200/jsonPath, 400 de validación y fecha inválida.
  - [X] Verificación contra PostgreSQL real con una base scratch (`wms_report4_test`, perfil `local` + HTTP con sesión `ADMINISTRADOR`): orden dada de baja excluida, orden `RECIBIDA` con `fecha_recepcion` NULL contada en `recibidasSinFecha` y fuera del promedio, proveedor activo sin órdenes con ceros, proveedor dado de baja con actividad con `activo=false`, proveedor dado de baja sin actividad ausente, proveedor con valoraciones sin órdenes, y bordes de período (`2026-03-10 00:00` y `2026-03-12 23:59:59` incluidos; `2026-03-09 23:59` y `2026-03-13 00:00` excluidos). También se probaron ambos endpoints sin fechas y los 400 de `from > to` y fecha inválida. No quedaron queries de este prompt sin verificar contra PostgreSQL real.
  - [X] Documentación: README (tabla unificada de reportes y "Limitaciones conocidas") y AGENTS.md (estructura, criterio de bajas, endpoints y tests). TODO actualizado.
- [X] **5 — Auditoría de bajas (prompt 5).**
  - [X] `GET /api/reportes/auditoria/bajas?from&to&entidad&limit=100`: SQL nativo con `UNION ALL` de `usuario`, `producto`, `proveedor`, `ubicacion`, `orden_compra` y `orden_retiro`; período por `fecha_baja` con `ReportPeriod`; `entidad` validada contra lista blanca (case-insensitive, default `"TODAS"`, nunca `null` hacia la query); `limit` 1–500 (default 100); `LEFT JOIN usuario` para `usuarioBaja`; orden `fecha_baja DESC, entidad, id_entidad`.
  - [X] `BajaAuditoriaDTO` con `entidad`, `idEntidad`, `descripcion`, `fechaBaja`, `idUsuarioBaja`, `usuarioBaja`; descripciones armadas en SQL según el formato pedido.
  - [X] Seguridad: 3 filas nuevas en `RoleAuthorizationTest` (ADMINISTRADOR `true`; OPERARIO y ANONIMO `false`).
  - [X] Tests: `ReportServiceTest` (mapeo, `entidad` inválida/case-insensitive, `limit` 0/501, fila sin usuario de baja) y `ReportControllerTest` (200 + jsonPath, 400 de entidad inválida y 400 de fecha malformada). Suite completa: 367 tests, 0 failures, 0 errors.
  - [X] Verificación contra PostgreSQL real con base scratch (`wms_report5_test`, perfil `local` + HTTP con sesión `ADMINISTRADOR`): bajas en las seis tablas, una baja manual sin `id_usuario_baja`, bordes de período (`2026-03-10 00:00` y `2026-03-12 23:59:59` incluidos; `2026-03-09 23:59:59` y `2026-03-13 00:00` excluidos), filtro por entidad y `limit=1`; también 400 de entidad inválida, fecha malformada y `from > to`, y 403 para anónimo/OPERARIO.
  - [ ] **No verificado / limitaciones:** la base scratch no tenía filas dadas de baja en las seis tablas simultáneamente con `id_usuario_baja` apuntando a un usuario también dado de baja (sí se cubrió el caso `id_usuario_baja = null`); no se probó con otra zona horaria (el schema usa `TIMESTAMP` sin zona y `LocalDateTime`); no hay paginación más allá de `limit` ni historial de creación/modificación.
- [ ] **Pendientes de reportes (evolución).**
  - [ ] Reportes adicionales que se definan (por ejemplo movimientos por período).
  - [ ] Base de datos de test con Testcontainers (mismo ítem 8 de seguridad; no implementar ahora).
  - [X] Reactivación de registros dados de baja: usuarios (17) y productos, proveedores y ubicaciones (18).
  - [ ] Revocación de sesiones abiertas al dar de baja un usuario (hoy siguen válidas hasta expirar).
  - [ ] Futuro: kardex de stock para evolución histórica (hoy `stock` es un snapshot y no hay historial de cantidades).
  - [ ] Futuro: endpoint de cancelación de órdenes de compra (hasta entonces `ordenesCanceladas` será 0).
  - [ ] (Opcional) auditoría de bajas.
  - [ ] Definir si un producto cuyo último movimiento apunta a una ubicación dada de baja debe mostrarse con ubicación `null` (comportamiento actual) o reagruparse; hoy conserva `fechaUltimoMovimiento`.
