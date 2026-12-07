package big_three.wms.repository;

import big_three.wms.model.Stock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface StockRepository extends JpaRepository<Stock, Long> {

    /**
     * Suma los deltas al stock en un único UPDATE atómico. La condición del WHERE impide que
     * alguna de las cantidades quede negativa: si no alcanza, no se toca la fila y devuelve 0.
     * Al ser un solo UPDATE, PostgreSQL bloquea la fila mientras dura la transacción y dos
     * pedidos concurrentes sobre el mismo producto se aplican uno detrás del otro, sin
     * perder ninguna actualización (ver docs/correcciones/01-stock-atomico.md).
     *
     * @return cantidad de filas actualizadas: 1 si se aplicó, 0 si no existe la fila o no alcanza
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Stock s
            SET s.cantidadDisponible = s.cantidadDisponible + :deltaDisponible,
                s.cantidadPendiente = s.cantidadPendiente + :deltaPendiente,
                s.fechaHora = :ahora
            WHERE s.idProducto = :idProducto
              AND s.cantidadDisponible + :deltaDisponible >= 0
              AND s.cantidadPendiente + :deltaPendiente >= 0
            """)
    int ajustarCantidades(@Param("idProducto") Long idProducto,
                          @Param("deltaDisponible") int deltaDisponible,
                          @Param("deltaPendiente") int deltaPendiente,
                          @Param("ahora") LocalDateTime ahora);
}
