# 14 — Paginación de movimientos físicos

## Problema

`GET /api/movimientos-fisicos` devolvía **toda** la tabla (o todos los de un producto,
usuario o rango) en una sola respuesta. `movimiento_fisico` es append-only: cada vez que
se mueve un producto se agrega una fila y nunca se borra. Con un año de operación son
decenas de miles de filas cargadas en memoria, serializadas a JSON y mandadas al
navegador en cada consulta.

## Por qué solo este listado

Se evaluó paginar también productos y órdenes, pero:

- productos y órdenes crecen con la actividad real del depósito y se filtran por estado
  (las dadas de baja no se listan);
- paginarlos cambia el formato de respuesta de cuatro pantallas del frontend a la vez.

Se pagina solo el listado que crece sin límite. Si más adelante los otros crecen, se usa
el mismo `PageResponseDTO`.

## Solución

- `GET /api/movimientos-fisicos?page=0&size=50`
  - `page` empieza en 0 (default 0);
  - `size` default 50, entre 1 y 200 (fuera de rango → 400);
  - los filtros (`idProduct`, `idUser`, `from`+`to`) siguen igual;
  - orden: **más reciente primero** en todos los casos (antes el filtro por rango
    ordenaba por producto; se unificó porque en un historial lo útil es ver lo último).
- Respuesta:

```json
{
  "content": [ { "idProduct": 1, "dateTime": "...", "idLocationFrom": 10, "idLocationTo": 20, "idUser": 30 } ],
  "page": 0,
  "size": 50,
  "totalElements": 1234,
  "totalPages": 25
}
```

- `PageResponseDTO<T>` es propio: Spring desaconseja serializar `PageImpl` directamente
  porque su JSON no es estable entre versiones.
- Las queries del repositorio tienen `countQuery` explícito con `COUNT(*)`: la entidad
  tiene clave compuesta (`id_producto`, `fecha_hora`) y el conteo derivado sobre la
  entidad depende de cómo Hibernate traduzca esa clave.
- El índice que ya existe sirve: la PK `(id_producto, fecha_hora)` para el filtro por
  producto, `idx_movimiento_fecha` para el orden y el rango, `idx_movimiento_usuario`
  para el filtro por usuario.

## Impacto en el frontend

**Cambio incompatible**: la respuesta pasa de ser un array a un objeto. En Angular:
leer `respuesta.content` en lugar de la respuesta directa, y usar `totalElements` /
`totalPages` para el paginador (`MatPaginator` usa los mismos conceptos).

## Archivos

- `dto/PageResponseDTO.java` (nuevo).
- `repository/PhysicalMovementRepository.java`: queries paginadas.
- `service/PhysicalMovementService.java`: métodos con `page`/`size` y validación.
- `controller/PhysicalMovementController.java`: parámetros `page` y `size`.
- Tests: `PhysicalMovementServiceTest` y `PhysicalMovementControllerTest` reescritos
  para la respuesta paginada (incluyen defaults, `page`/`size` explícitos y límites).
- `AGENTS.md`, `README.md`.
