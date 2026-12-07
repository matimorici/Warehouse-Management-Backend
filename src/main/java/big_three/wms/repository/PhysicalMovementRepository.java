package big_three.wms.repository;

import big_three.wms.model.PhysicalMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

/**
 * Movimientos físicos paginados, siempre del más reciente al más viejo. Los countQuery son
 * explícitos con COUNT(*) porque la entidad tiene clave compuesta (@IdClass) y el conteo
 * derivado sobre la entidad depende de cómo Hibernate traduzca una clave de dos columnas.
 * Ver docs/correcciones/14-paginacion-movimientos.md
 */
public interface PhysicalMovementRepository extends JpaRepository<PhysicalMovement, PhysicalMovement.PhysicalMovementId> {

    @Query(value = "SELECT m FROM PhysicalMovement m ORDER BY m.dateTime DESC, m.idProduct ASC",
            countQuery = "SELECT COUNT(*) FROM PhysicalMovement m")
    Page<PhysicalMovement> findPage(Pageable pageable);

    @Query(value = """
            SELECT m FROM PhysicalMovement m
            WHERE m.idProduct = :idProduct
            ORDER BY m.dateTime DESC
            """,
            countQuery = "SELECT COUNT(*) FROM PhysicalMovement m WHERE m.idProduct = :idProduct")
    Page<PhysicalMovement> findPageByIdProduct(@Param("idProduct") Long idProduct, Pageable pageable);

    @Query(value = """
            SELECT m FROM PhysicalMovement m
            WHERE m.idUser = :idUser
            ORDER BY m.dateTime DESC, m.idProduct ASC
            """,
            countQuery = "SELECT COUNT(*) FROM PhysicalMovement m WHERE m.idUser = :idUser")
    Page<PhysicalMovement> findPageByIdUser(@Param("idUser") Long idUser, Pageable pageable);

    @Query(value = """
            SELECT m FROM PhysicalMovement m
            WHERE m.dateTime >= :from AND m.dateTime <= :to
            ORDER BY m.dateTime DESC, m.idProduct ASC
            """,
            countQuery = """
            SELECT COUNT(*) FROM PhysicalMovement m
            WHERE m.dateTime >= :from AND m.dateTime <= :to
            """)
    Page<PhysicalMovement> findPageByDateTimeRange(@Param("from") LocalDateTime from,
                                                   @Param("to") LocalDateTime to,
                                                   Pageable pageable);
}
