package big_three.wms.service;

import big_three.wms.exception.ConflictException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Recalcula las vistas materializadas de los reportes por período (migración V9) y guarda
 * cuándo se hizo en {@code reporte_refresco}. Corre solo con un cron configurable
 * ({@code app.reportes.refresco-cron}, por defecto cada 30 minutos) y a pedido con
 * {@code POST /api/reportes/refrescar}. Ver docs/correcciones/15-cache-de-reportes.md
 */
@Service
public class ReporteRefrescoService {

    private static final Logger log = LoggerFactory.getLogger(ReporteRefrescoService.class);

    /** Sentencias completas y fijas: no se arma SQL concatenando texto (regla S2077 de Sonar). */
    static final List<String> REFRESCOS = List.of(
            "REFRESH MATERIALIZED VIEW CONCURRENTLY mv_retiro_dia_producto",
            "REFRESH MATERIALIZED VIEW CONCURRENTLY mv_retiro_dia_usuario",
            "REFRESH MATERIALIZED VIEW CONCURRENTLY mv_movimiento_dia_usuario",
            "REFRESH MATERIALIZED VIEW CONCURRENTLY mv_compra_dia_proveedor",
            "REFRESH MATERIALIZED VIEW CONCURRENTLY mv_recepcion_dia_proveedor",
            "REFRESH MATERIALIZED VIEW CONCURRENTLY mv_valoracion_dia_proveedor");

    private final JdbcTemplate jdbcTemplate;
    // Evita dos refrescos a la vez dentro de esta instancia (el cron y un pedido manual).
    private final AtomicBoolean enCurso = new AtomicBoolean(false);

    public ReporteRefrescoService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Recalcula todas las vistas. CONCURRENTLY: los reportes se pueden seguir consultando
     * mientras tanto (ven los datos anteriores hasta que termina).
     *
     * @return fecha y hora hasta la que quedan actualizados los reportes (el inicio del refresco)
     */
    public LocalDateTime refrescar() {
        if (!enCurso.compareAndSet(false, true)) {
            throw new ConflictException("Ya hay una actualización de reportes en curso");
        }
        try {
            // Se toma antes de refrescar: lo que se cargue mientras corre puede no entrar en
            // las vistas, así que la hora informada no puede ser posterior al inicio.
            LocalDateTime inicio = LocalDateTime.now();
            long inicioMs = System.currentTimeMillis();
            for (String refresco : REFRESCOS) {
                jdbcTemplate.execute(refresco);
            }
            jdbcTemplate.update("UPDATE reporte_refresco SET fecha_hora = ? WHERE id = 1", inicio);
            LocalDateTime datosHasta = datosHasta();
            log.info("Reportes actualizados en {} ms (datos hasta {})", System.currentTimeMillis() - inicioMs, datosHasta);
            return datosHasta;
        } finally {
            enCurso.set(false);
        }
    }

    public LocalDateTime datosHasta() {
        return jdbcTemplate.queryForObject("SELECT fecha_hora FROM reporte_refresco WHERE id = 1", LocalDateTime.class);
    }

    @Scheduled(cron = "${app.reportes.refresco-cron:0 */30 * * * *}")
    public void refrescoProgramado() {
        try {
            refrescar();
        } catch (ConflictException e) {
            log.info("Actualización programada de reportes omitida: ya había una en curso");
        } catch (RuntimeException e) {
            // Si falla, los reportes siguen mostrando los últimos datos calculados.
            log.error("Falló la actualización programada de reportes", e);
        }
    }
}
