# 15 — Caché de reportes por período (vistas materializadas)

## Idea

En vez de recorrer las tablas de órdenes en cada pedido, los reportes por período leen
**totales por día ya calculados**. Un proceso programado los recalcula cada tanto, y un
rango cualquiera (`from`/`to`) se responde sumando los días que lo componen.

## Qué reportes usan la caché y cuáles no

| Reporte | Fuente |
|---------|--------|
| `productos/mas-retirados` | `mv_retiro_dia_producto` |
| `retiros/por-periodo` | `mv_retiro_dia_usuario` (sumado por día/semana/mes) |
| `operarios/actividad` | `mv_retiro_dia_usuario` + `mv_movimiento_dia_usuario` |
| `ordenes-compra/resumen` | `mv_compra_dia_proveedor` |
| `proveedores/ranking` | `mv_valoracion_dia_proveedor` + `mv_recepcion_dia_proveedor` |
| `stock-bajo`, `stock-por-proveedor`, `ubicacion-actual`, `ocupacion` | **en vivo**: muestran el estado actual; cachearlos los volvería incorrectos, y son una consulta barata |
| `productos/sin-rotacion` | **en vivo**: es un "no existe retiro" por producto, rápido con los índices de V6 |
| `auditoria/bajas` | **en vivo**: ya tiene `LIMIT` y lee pocas filas |

## Por qué vistas materializadas y no tablas propias con un cron

Las órdenes viejas **cambian**: se dan de baja (baja lógica) o se editan. Con tablas
propias, el cron tendría que saber qué días tocar. `REFRESH MATERIALIZED VIEW`
recalcula todo desde cero, así que siempre queda consistente con las órdenes, y con
`CONCURRENTLY` los reportes se pueden seguir consultando mientras se recalcula (ven los
datos anteriores hasta que termina).

## Detalles de diseño

- **Grano diario.** Los reportes ya reciben fechas (`LocalDate`) y el período va de las
  00:00 del `from` a las 00:00 del día siguiente al `to` (`ReportPeriod`), así que sumar
  días da exactamente el mismo resultado que filtrar por hora.
- **Sumas y conteos, no promedios.** Un promedio de promedios diarios es incorrecto.
  Por eso `mv_recepcion_dia_proveedor` guarda `suma_dias` + `ordenes`, y
  `mv_valoracion_dia_proveedor` guarda `suma_tiempo_entrega` +
  `cantidad_tiempo_entrega` (AVG ignora los nulls). El promedio se calcula al consultar.
- **Contar órdenes sin duplicar.** Cada orden es de un día, un operario y un proveedor,
  así que sumar los conteos diarios no cuenta dos veces la misma orden. Cada orden tiene
  una sola línea por producto (PK), así que en `mv_retiro_dia_producto` `COUNT(*)` es la
  cantidad de órdenes.
- **Lo que sigue en vivo dentro de un reporte**: los datos de producto, proveedor y
  usuario (nombre, si está activo) se unen al consultar, y `recibidasSinFecha` del
  ranking (no depende del período y son pocas filas).
- **`CAST(... AS bigint)`** en las sumas: en PostgreSQL `SUM(bigint)` devuelve `numeric`,
  y las proyecciones esperan `Long`.

## Cuándo se actualiza

- **Automático**: `app.reportes.refresco-cron` (por defecto `0 */30 * * * *`, cada 30
  minutos). Se apaga con `app.reportes.refresco-habilitado=false`.
- **A pedido**: `POST /api/reportes/refrescar` (solo `ADMINISTRADOR`) recalcula ya y
  responde `{ "datosHasta": "2026-12-07T11:00:00" }`. Si ya hay uno corriendo, 409.
- **Frescura**: los reportes cacheados devuelven el header
  `X-Reporte-Datos-Hasta: 2026-12-07T11:00` (expuesto en CORS para Angular). El frontend
  puede mostrar "Datos actualizados a las 11:00" y un botón "Actualizar".
- **Qué hora se informa**: la del **inicio** del refresco. Lo que se carga mientras corre
  puede no entrar en los totales, así que informar la hora de fin prometería datos que
  quizás no están.
- Si un refresco falla, se loguea y los reportes siguen mostrando los últimos datos.

Con una sola instancia del backend alcanza con el `AtomicBoolean` que evita dos
refrescos simultáneos. Si algún día corren varias instancias, conviene ShedLock para que
el cron corra en una sola.

## Verificación hecha

Se aplicaron las migraciones V1–V9 en un PostgreSQL 16 real con datos de prueba (días
distintos, bordes 23:59:59 y 00:00, órdenes dadas de baja, productos, proveedores y
usuarios dados de baja, órdenes recibidas sin fecha de recepción, valoraciones sin
tiempo de entrega) y se compararon **las 8 consultas viejas contra las nuevas** en
5 rangos de fechas (más `limit=1` y agrupación DIA/SEMANA/MES): mismos resultados en
todos los casos. También se probó `REFRESH MATERIALIZED VIEW CONCURRENTLY` dentro y
fuera de una transacción.

Después se probó también con la app levantada: `POST /api/reportes/refrescar` actualiza
los reportes y la suite completa pasa.

## ¿Cuánto mejora?

Medido en un PostgreSQL local con datos inventados de 2 años (mediana de 7 corridas; los
resultados de ambas formas son iguales):

| Retiros | Reporte (2 años) | Consulta directa | Con vistas | Refrescar las 6 vistas |
|---------|------------------|------------------|------------|------------------------|
| 5.000 | Más retirados | 7 ms | 4 ms | 133 ms |
| 200.000 | Más retirados | 371 ms | 39 ms | 4,3 s |

Con pocos datos casi no se nota: es una decisión pensada para escalar. A cambio, el
refresco corre aunque nadie mire los reportes; si se consultan poco, conviene espaciar
el cron.

## Archivos

- `db/migration/V9__vistas_reportes_diarios.sql`: 6 vistas + `reporte_refresco`.
- `repository/ReportRepository.java`: las 8 consultas por período leen las vistas
  (mismas proyecciones, el service no cambió).
- `service/ReporteRefrescoService.java` (nuevo), `config/SchedulingConfig.java` (nuevo).
- `controller/ReportController.java`: header `X-Reporte-Datos-Hasta` y
  `POST /refrescar`.
- `config/SecurityConfig.java`: header expuesto en CORS.
- `application.properties`: `app.reportes.refresco-cron`, `app.reportes.refresco-habilitado`.
- Tests: `ReporteRefrescoServiceTest` (nuevo), `ReportControllerTest` (header, refrescar,
  409), `RoleAuthorizationTest` (permisos de `/refrescar`).
