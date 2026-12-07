package big_three.wms.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formato único del CUIL en la base: {@code XX-XXXXXXXX-X}. El usuario puede escribirlo con o
 * sin guiones (y con espacios alrededor); antes de guardarlo o buscarlo se normaliza, así el
 * mismo CUIL no puede quedar dos veces con formatos distintos y la restricción UNIQUE sirve.
 * Ver docs/correcciones/16-cuil-unico.md
 */
public final class Cuil {

    private static final Pattern FORMATO = Pattern.compile("^(\\d{2})-?(\\d{8})-?(\\d)$");

    private Cuil() {
    }

    /**
     * Devuelve el CUIL como {@code XX-XXXXXXXX-X}. Si el texto no tiene la forma de un CUIL lo
     * devuelve sin cambios (recortado): la validación del DTO o el login se encargan de
     * rechazarlo.
     */
    public static String normalizar(String cuil) {
        if (cuil == null) {
            return null;
        }
        String limpio = cuil.trim();
        Matcher m = FORMATO.matcher(limpio);
        if (!m.matches()) {
            return limpio;
        }
        return m.group(1) + "-" + m.group(2) + "-" + m.group(3);
    }
}
