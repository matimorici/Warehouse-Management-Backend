package big_three.wms.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReporteRefrescoServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private ReporteRefrescoService service;

    @Test
    void refrescar_refreshesEveryViewConcurrentlyThenStoresTimestamp() {
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 7, 11, 0);
        when(jdbcTemplate.queryForObject(anyString(), eq(LocalDateTime.class))).thenReturn(ahora);

        LocalDateTime datosHasta = service.refrescar();

        assertEquals(ahora, datosHasta);
        InOrder orden = inOrder(jdbcTemplate);
        orden.verify(jdbcTemplate).execute("REFRESH MATERIALIZED VIEW CONCURRENTLY mv_retiro_dia_producto");
        orden.verify(jdbcTemplate).execute("REFRESH MATERIALIZED VIEW CONCURRENTLY mv_retiro_dia_usuario");
        orden.verify(jdbcTemplate).execute("REFRESH MATERIALIZED VIEW CONCURRENTLY mv_movimiento_dia_usuario");
        orden.verify(jdbcTemplate).execute("REFRESH MATERIALIZED VIEW CONCURRENTLY mv_compra_dia_proveedor");
        orden.verify(jdbcTemplate).execute("REFRESH MATERIALIZED VIEW CONCURRENTLY mv_recepcion_dia_proveedor");
        orden.verify(jdbcTemplate).execute("REFRESH MATERIALIZED VIEW CONCURRENTLY mv_valoracion_dia_proveedor");
        orden.verify(jdbcTemplate).update("UPDATE reporte_refresco SET fecha_hora = LOCALTIMESTAMP WHERE id = 1");
    }

    @Test
    void refrescar_failure_releasesLockSoNextRefreshCanRun() {
        doThrow(new RuntimeException("db caída")).doNothing().when(jdbcTemplate).execute(anyString());
        when(jdbcTemplate.queryForObject(anyString(), eq(LocalDateTime.class))).thenReturn(LocalDateTime.now());

        assertThrows(RuntimeException.class, () -> service.refrescar());
        assertDoesNotThrow(() -> service.refrescar());
    }

    @Test
    void refrescoProgramado_swallowsErrors() {
        doThrow(new RuntimeException("db caída")).when(jdbcTemplate).execute(anyString());

        assertDoesNotThrow(() -> service.refrescoProgramado());
        verify(jdbcTemplate, never()).update(anyString());
    }
}
