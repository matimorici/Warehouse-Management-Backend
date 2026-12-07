package big_three.wms.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CuilTest {

    @Test
    void normalizar_withoutHyphens_addsThem() {
        assertEquals("20-12345678-9", Cuil.normalizar("20123456789"));
    }

    @Test
    void normalizar_alreadyNormalized_staysTheSame() {
        assertEquals("20-12345678-9", Cuil.normalizar("20-12345678-9"));
    }

    @Test
    void normalizar_trimsSpaces() {
        assertEquals("20-12345678-9", Cuil.normalizar("  20-12345678-9 "));
    }

    @Test
    void normalizar_partialHyphens_isNormalized() {
        assertEquals("20-12345678-9", Cuil.normalizar("2012345678-9"));
    }

    @Test
    void normalizar_notACuil_returnsTrimmedInput() {
        assertEquals("abc", Cuil.normalizar(" abc "));
        assertEquals("20-1234-9", Cuil.normalizar("20-1234-9"));
    }

    @Test
    void normalizar_null_returnsNull() {
        assertNull(Cuil.normalizar(null));
    }
}
