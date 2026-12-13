package big_three.wms.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Activa las tareas programadas (refresco de reportes). Se puede apagar con
 * {@code app.reportes.refresco-habilitado=false}, por ejemplo en tests de integración.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.reportes.refresco-habilitado", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
