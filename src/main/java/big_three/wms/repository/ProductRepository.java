package big_three.wms.repository;

import big_three.wms.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    // Con la convención de nombres "existsBy" + "NombreCampo", Spring Boot crea la consulta a la base de datos automáticamente
    boolean existsByCodigoBarras(String codigoBarras);

    // Incluye los dados de baja: el código de barras es único en toda la tabla.
    Optional<Product> findByCodigoBarras(String codigoBarras);

     @Query(value = "SELECT nextval('codigo_interno_seq')", nativeQuery = true)
     Long obtenerSiguienteSecuencia();

    // Solo activos
    List<Product> findByFechaBajaIsNull();
    Optional<Product> findByIdProductoAndFechaBajaIsNull(Long id);
    boolean existsByIdProductoAndFechaBajaIsNull(Long id);
    boolean existsByProveedor_IdProveedorAndFechaBajaIsNull(Long idProveedor);

    /**
     * Indica si al proveedor se le puede comprar el producto: es su proveedor principal o
     * figura como proveedor adicional en producto_proveedor.
     */
    @Query("""
            SELECT COUNT(p) > 0
            FROM Product p
            WHERE p.idProducto = :idProducto
              AND (p.proveedor.idProveedor = :idProveedor
                   OR EXISTS (SELECT 1 FROM ProductoProveedor pp
                              WHERE pp.idProducto = p.idProducto
                                AND pp.idProveedor = :idProveedor))
            """)
    boolean isSoldBySupplier(@Param("idProducto") Long idProducto, @Param("idProveedor") Long idProveedor);
}
