-- ============================================================================
-- WMS — Migración V10: CUIL único y con un solo formato
-- Flyway — PostgreSQL
-- ============================================================================
-- El alta de usuarios aceptaba el CUIL con guiones (20-12345678-9) o sin
-- guiones (20123456789), así que la misma persona podía quedar dos veces.
-- La app ahora normaliza siempre a XX-XXXXXXXX-X (clase util.Cuil); esta
-- migración deja los datos existentes igual y agrega la restricción UNIQUE.
--
-- Si después de normalizar hay CUIL repetidos, la migración se detiene con
-- un mensaje que los lista: hay que decidir a mano qué usuario queda (ver
-- docs/correcciones/16-cuil-unico.md) y volver a arrancar la app.
-- ============================================================================

-- 1. Espacios y formato sin guiones → XX-XXXXXXXX-X.
UPDATE usuario SET cuil = BTRIM(cuil) WHERE cuil <> BTRIM(cuil);

UPDATE usuario
SET cuil = SUBSTRING(cuil FROM 1 FOR 2) || '-' || SUBSTRING(cuil FROM 3 FOR 8) || '-' || SUBSTRING(cuil FROM 11 FOR 1)
WHERE cuil ~ '^[0-9]{11}$';

-- 2. Cortar con un mensaje claro si hay repetidos.
DO $$
DECLARE
    repetidos TEXT;
BEGIN
    SELECT STRING_AGG(cuil || ' (ids ' || ids || ')', '; ')
    INTO repetidos
    FROM (
        SELECT cuil, STRING_AGG(CAST(id_usuario AS TEXT), ', ' ORDER BY id_usuario) AS ids
        FROM usuario
        GROUP BY cuil
        HAVING COUNT(*) > 1
    ) d;

    IF repetidos IS NOT NULL THEN
        RAISE EXCEPTION 'No se puede hacer único usuario.cuil: hay CUIL repetidos: %. Ver docs/correcciones/16-cuil-unico.md', repetidos;
    END IF;
END $$;

-- 3. Restricción UNIQUE (crea su propio índice).
ALTER TABLE usuario ADD CONSTRAINT uk_usuario_cuil UNIQUE (cuil);

-- El índice simple de V6 queda redundante con el de la restricción.
DROP INDEX IF EXISTS idx_usuario_cuil;
