# Warehouse Management Backend (WMS)

Backend REST API para gestionar productos, proveedores, stock, ubicaciones y órdenes de un almacén.

## Tecnologías

- **Java 25** + **Spring Boot 4.1.0**
- **PostgreSQL** como base de datos
- **Spring Data JPA** para el acceso a datos
- **Flyway** para las migraciones del schema
- **Spring Security** para autenticación y autorización
- **Lombok** para reducir boilerplate
- **ZXing 3.5.3** para generar códigos de barras
- **Maven** con wrapper incluido (`./mvnw`)
- **Angular** como frontend separado (`localhost:4200`)

## Requisitos previos

- **Java 25**.
- **PostgreSQL** corriendo en `localhost:5432`.
- **Maven** no hace falta instalarlo: el repo incluye `./mvnw`.
- **Angular CLI** solo si vas a trabajar con el frontend.

## Puesta en marcha

### 1. Crear la base de datos

Creá una base PostgreSQL llamada `wms_db`. Las tablas las crea Flyway al arrancar:

```sql
CREATE DATABASE wms_db;
```

### 2. Configurar credenciales locales

Desde la raíz del repo, copiá el archivo de ejemplo:

```bash
cp src/main/resources/application-local.properties.example src/main/resources/application-local.properties
```

Completá `DB_USERNAME` y `DB_PASSWORD` con tus credenciales de PostgreSQL. El archivo está en `.gitignore` y no se sube.

Para desarrollo local por HTTP, el ejemplo ya trae `server.servlet.session.cookie.secure=false`. Esa línea es solo para local: en producción la cookie debe seguir siendo `Secure`.

### 3. Ejecutar con el perfil `local`

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

La API queda en **http://localhost:8080**. En IntelliJ, poné `local` en **Active profiles** de la configuración de `WmsApplication`.

### Build y tests

```bash
./mvnw clean compile
./mvnw test
./mvnw package
```

`./mvnw test` incluye tests que usan PostgreSQL local (no hay perfil H2).

## Usuario administrador por defecto

La migración `V3` crea el usuario `20-00000000-1` con contraseña `Admin1234` y rol `ADMINISTRADOR`. Se puede usar con `POST /api/auth/login`.

## Migraciones

Flyway corre automáticamente al arrancar, antes que Hibernate, y aplica los scripts de `src/main/resources/db/migration/`.
Las migraciones ya aplicadas son inmutables; un cambio nuevo va en `V<n+1>__descripcion.sql`.
No hay rollback automático: si una migración sale mal, se escribe una compensatoria `V<n+1>`.
`ddl-auto=validate` queda como red de seguridad: Hibernate solo verifica que las entidades coincidan con el schema.

## Autenticación y autorización

- Login por sesión (`HttpSession`), no JWT. La cookie `JSESSIONID` expira a los 90 minutos de inactividad.
- CSRF: el backend emite la cookie `XSRF-TOKEN`; en `POST`/`PUT`/`DELETE` (incluido login) hay que enviar el header `X-XSRF-TOKEN`. En Angular usá `withCredentials: true`; con URL absoluta, el interceptor XSRF puede no aplicar, así que usá un proxy o un interceptor propio.

| Ruta | Acceso |
|------|--------|
| `POST /api/auth/login` | Público |
| `/api/usuarios/**` | Solo `ADMINISTRADOR` |
| `GET /api/proveedores/**` | `OPERARIO` o `ADMINISTRADOR` |
| `POST`/`PUT`/`DELETE /api/proveedores/**` | Solo `ADMINISTRADOR` |
| Productos, órdenes de retiro y compra, ubicaciones, valoraciones y movimientos físicos | `OPERARIO` o `ADMINISTRADOR` |
| `/api/reportes/**` | Solo `ADMINISTRADOR` |
| Cualquier otra ruta | Autenticado |

Sin sesión o sin el rol requerido, la respuesta es `403`.

Tras 5 intentos fallidos para un mismo CUIL, el login se bloquea 15 minutos y responde `429`; un login exitoso reinicia el contador.
Los eventos de seguridad (login, logout, bloqueos y accesos denegados) se registran con CUIL e IP, sin contraseñas ni tokens.

## API REST

Todas las rutas están bajo `/api/`. CORS es global: permite el origen de `app.cors.allowed-origin` (`http://localhost:4200` por defecto) con credenciales.

| Método | Ruta | Descripción |
|--------|------|-------------|
| `POST` | `/api/auth/login` | Inicia sesión |
| `POST` | `/api/auth/logout` | Cierra la sesión |
| `POST` | `/api/usuarios` | Crea un usuario |
| `GET` | `/api/usuarios[/{id}]` | Lista usuarios activos o busca uno por ID |
| `POST` | `/api/usuarios/{id}/reactivar` | Reactiva un usuario dado de baja (queda registrado) |
| `DELETE` | `/api/usuarios/{id}` | Baja lógica del usuario |
| `POST` | `/api/productos` | Crea un producto y su stock |
| `GET` | `/api/productos[/{id}]` | Lista productos con stock o busca uno por ID |
| `PUT` | `/api/productos/{id}` | Actualiza un producto |
| `DELETE` | `/api/productos/{id}` | Baja lógica (solo sin stock disponible) |
| `POST` | `/api/productos/{id}/reactivar` | Reactiva un producto dado de baja (su proveedor tiene que estar activo) |
| `GET` | `/api/productos/{id}/stock` | Consulta el stock |
| `PUT` | `/api/productos/{id}/stock` | Actualiza el stock |
| `GET` | `/api/productos/{id}/barcode` | Devuelve el código de barras como PNG |
| `GET` | `/api/productos/{id}/proveedores` | Proveedores del producto (principal + adicionales) |
| `POST` | `/api/productos/{id}/proveedores/{idProveedor}` | Agrega un proveedor adicional al producto |
| `DELETE` | `/api/productos/{id}/proveedores/{idProveedor}` | Quita un proveedor adicional (sin órdenes pendientes) |
| `POST` | `/api/proveedores` | Crea un proveedor |
| `GET` | `/api/proveedores[/{id}]` | Lista proveedores activos o busca uno por ID |
| `PUT` | `/api/proveedores/{id}` | Actualiza un proveedor |
| `DELETE` | `/api/proveedores/{id}` | Baja lógica (sin productos activos ni órdenes pendientes) |
| `POST` | `/api/proveedores/{id}/reactivar` | Reactiva un proveedor dado de baja |
| `POST` | `/api/ubicaciones` | Crea una ubicación |
| `GET` | `/api/ubicaciones[/{id}]` | Lista ubicaciones activas o busca una por ID |
| `PUT` | `/api/ubicaciones/{id}` | Actualiza una ubicación |
| `DELETE` | `/api/ubicaciones/{id}` | Baja lógica (sin productos activos en la ubicación) |
| `POST` | `/api/ubicaciones/{id}/reactivar` | Reactiva una ubicación dada de baja |
| `POST` | `/api/valoraciones-proveedor` | Crea una valoración |
| `GET` | `/api/valoraciones-proveedor[/{id}]` | Lista valoraciones (acepta `?idSupplier=`) o busca una por ID |
| `PUT` | `/api/valoraciones-proveedor/{id}` | Actualiza una valoración (no cambia el proveedor) |
| `DELETE` | `/api/valoraciones-proveedor/{id}` | Elimina una valoración |
| `POST` | `/api/ordenes-retiro` | Crea una orden de retiro |
| `GET` | `/api/ordenes-retiro[/{id}]` | Lista órdenes (resumen) o busca una con líneas |
| `PUT` | `/api/ordenes-retiro/{id}` | Actualiza una orden de retiro |
| `DELETE` | `/api/ordenes-retiro/{id}` | Baja lógica y revierte stock |
| `POST` | `/api/ordenes-compra` | Crea una orden de compra |
| `GET` | `/api/ordenes-compra[/{id}]` | Lista órdenes (resumen) o busca una con líneas |
| `PUT` | `/api/ordenes-compra/{id}` | Actualiza una orden de compra (solo si está `PENDIENTE`) |
| `PUT` | `/api/ordenes-compra/{id}/recibir` | Marca la orden como recibida y suma stock |
| `DELETE` | `/api/ordenes-compra/{id}` | Baja lógica y revierte stock si fue recibida |
| `POST` | `/api/movimientos-fisicos` | Registra un movimiento físico (append-only) |
| `GET` | `/api/movimientos-fisicos` | Lista paginada de movimientos, más recientes primero (`?page=0&size=50`, máx. 200); filtros `?idProduct=`, `?idUser=`, `?from=&to=` |
| `GET` | `/api/reportes/**` | Reportes de solo lectura (detalle en `AGENTS.md`) |
| `POST` | `/api/reportes/refrescar` | Recalcula ya los reportes por período (se recalculan solos cada 30 min) |

- Si `codigoBarras` se omite o va vacío al crear un producto, se genera automáticamente con formato `INT-XXXXXX`.
- `cantidadPendiente` son las unidades pedidas a proveedores que todavía no llegaron: crear una orden de compra la suma, recibirla pasa esas unidades a `cantidadDisponible` y darla de baja estando pendiente la descuenta.
- Crear o actualizar una orden de retiro resta `cantidadDisponible` (no toca `cantidadPendiente`); al darla de baja se revierte.
- El operario de una orden de retiro y el usuario de un movimiento físico salen de la sesión, no del body.
- Una orden de compra solo acepta productos que vende su proveedor (principal o adicional); si no, responde `409` con `codigo: "PRODUCTO_SIN_PROVEEDOR"`, `idProducto` e `idProveedor` para ofrecer asociarlos.
- Solo las órdenes de compra `PENDIENTE` se pueden editar; al dar de baja una recibida se descuenta lo que había sumado a `cantidadDisponible`.
- Los `DELETE` de usuarios, productos, proveedores, ubicaciones y órdenes son bajas lógicas.
- Los errores de validación devuelven `400` con mensajes en español.
- Un recurso inexistente o dado de baja devuelve `404`; un conflicto con una restricción de la base, `409`.

## Reportes

Solo los ve el administrador. Hay dos tipos:

- **Estado actual** (stock bajo, stock por proveedor, ubicación de productos, ocupación), productos sin rotación y auditoría de bajas: se consultan en el momento.
- **Por período** (más retirados, retiros por período, actividad por operario, resumen de compras y ranking de proveedores): leen totales por día ya calculados, para no recorrer todas las órdenes en cada consulta.

Esos totales se recalculan solos cada 30 minutos, o al momento con `POST /api/reportes/refrescar`. Por eso los reportes por período pueden estar un poco atrasados respecto del stock: el header `X-Reporte-Datos-Hasta` indica hasta qué hora están actualizados. La frecuencia se cambia con `app.reportes.refresco-cron`.

Está pensado para escalar: con pocos datos la diferencia casi no se nota, pero crece con la cantidad de órdenes.

## Bajas y reactivaciones

Usuarios, productos, proveedores, ubicaciones y órdenes no se borran: se marcan como dados de baja, para conservar el historial y no romper los registros que dependen de ellos.

- Usuarios, productos, proveedores y ubicaciones se pueden reactivar. Queda registrado quién lo hizo y cuándo.
- Las órdenes no se reactivan: al darlas de baja se revierte su efecto en el stock, así que hay que crear una nueva.
- Un usuario reactivado conserva su contraseña anterior. Todavía no hay forma de cambiarla desde la API (ver `TODO.md`).
- Si se da de alta un CUIL, CUIT o código de barras que pertenece a un registro dado de baja, la API responde `409` con su id para ofrecer reactivarlo.

## Documentación adicional

- `AGENTS.md`: referencia técnica detallada (entidades, reglas de negocio, tests, seguridad y convenciones).
- `TODO.md`: backlog y pendientes del proyecto.
- `docs/correcciones/`: correcciones de lógica de negocio y rendimiento (qué, por qué y cómo), cambios visibles para el frontend y decisiones pendientes.
