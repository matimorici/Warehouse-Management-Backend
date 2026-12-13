# 18 — Reactivar productos, proveedores y ubicaciones

Mismo criterio que la reactivación de usuarios (17), aplicado a las otras tres
entidades con baja lógica.

## Problema

Dar de baja un producto, proveedor o ubicación era irreversible desde la app. Y como
el código de barras y el CUIT son únicos en toda la tabla (incluidas las bajas), si un
proveedor volvía o se retomaba un producto, tampoco se lo podía cargar de nuevo.

## Solución

### Endpoints

| Método | Ruta | Permiso |
|--------|------|---------|
| `POST` | `/api/productos/{id}/reactivar` | operario y administrador (como el resto de productos) |
| `POST` | `/api/proveedores/{id}/reactivar` | solo administrador (como toda escritura de proveedores) |
| `POST` | `/api/ubicaciones/{id}/reactivar` | operario y administrador |

Todos:

1. buscan el registro aunque esté dado de baja (404 si no existe);
2. si ya está activo → 400;
3. guardan la baja que se deshace en `producto_reactivacion` / `proveedor_reactivacion` /
   `ubicacion_reactivacion` (V12), con quién y cuándo reactivó;
4. limpian `fecha_baja` e `id_usuario_baja` y devuelven el registro.

### Reglas propias de cada entidad

- **Producto**: solo si su **proveedor principal está activo**. Si no, 400 "El proveedor
  principal del producto está dado de baja: reactivarlo primero". Un producto activo con
  proveedor dado de baja no se podría editar ni comprar. El stock se conserva como
  quedó (al darlo de baja el disponible era 0).
- **Proveedor**: reactivarlo **no** reactiva sus productos; se reactivan uno por uno
  (puede que algunos no se quieran recuperar).
- **Ubicación**: sin condiciones. Vuelve vacía: los movimientos viejos que la tenían como
  destino siguen en el historial.

### Alta con el dato de un registro dado de baja

Igual que con el CUIL de usuarios (17): si se da de alta un producto con el **código de
barras** de uno dado de baja, o un proveedor con el **CUIT** de uno dado de baja, la
respuesta es **409** con lo necesario para ofrecer la reactivación:

```json
{ "error": "Ya existe un producto dado de baja con el código de barras 779123. Se puede reactivar.",
  "codigo": "PRODUCTO_DADO_DE_BAJA", "idProducto": 5 }
```

```json
{ "error": "Ya existe un proveedor dado de baja con el CUIT 30-71234567-8. Se puede reactivar.",
  "codigo": "PROVEEDOR_DADO_DE_BAJA", "idProveedor": 3 }
```

Si el registro existente está activo, sigue siendo 400. Las tres entidades usan la misma
excepción (`DadoDeBajaException`, de la que ahora hereda `UsuarioDadoDeBajaException`) y
un solo handler; cambia el código y el nombre del campo del id. Las ubicaciones no tienen
un dato único, así que no aplica.

### Auditoría

Igual que con los usuarios, la auditoría de bajas
(`GET /api/reportes/auditoria/bajas`) sigue mostrando las bajas que después se
reactivaron, con la descripción terminada en `— reactivado el …` (o `reactivada` para
ubicaciones). Probado en PostgreSQL con los filtros `TODAS`, `PROVEEDOR` y `UBICACION`.

## Decisiones

- **Una tabla de historial por entidad** (y no una genérica con `entidad` + `id`): así
  cada fila tiene clave foránea a su tabla y no pueden quedar referencias rotas.
- La tabla de usuarios (`usuario_reactivacion`, V11) quedó igual; V12 agrega las otras
  tres con la misma estructura.

## Archivos

- `db/migration/V12__reactivacion_de_productos_proveedores_ubicaciones.sql`.
- `model/{Producto,Proveedor,Ubicacion}Reactivacion.java` y sus repositorios.
- `service/ProductService.java`, `service/ProveedorService.java`,
  `service/LocationService.java`: método `reactivar`.
- `exception/DadoDeBajaException.java` (nuevo; `UsuarioDadoDeBajaException` hereda de ella)
  y un handler único en `GlobalExceptionHandler`.
- `ProductRepository.findByCodigoBarras`, `ProveedorRepository.findByCuit`; el alta en
  `ProductService` y `ProveedorService` distingue activo / dado de baja.
- `controller/ProductController.java`, `controller/ProveedorController.java`,
  `controller/LocationController.java`: `POST /{id}/reactivar`.
- `repository/ReportRepository.java`: auditoría de bajas con las reactivaciones.
- Tests: `reactivar_*` en los tres `*ServiceTest` (incluye producto con proveedor dado de
  baja) y en los tres `*ControllerTest`; `RoleAuthorizationTest` (permisos).
- `AGENTS.md`, `README.md`, `TODO.md`.
