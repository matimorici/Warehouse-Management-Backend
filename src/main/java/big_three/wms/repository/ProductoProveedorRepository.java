package big_three.wms.repository;

import big_three.wms.model.ProductoProveedor;
import big_three.wms.model.ProductoProveedor.ProductoProveedorId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductoProveedorRepository extends JpaRepository<ProductoProveedor, ProductoProveedorId> {

    List<ProductoProveedor> findByIdProducto(Long idProducto);

    boolean existsByIdProductoAndIdProveedor(Long idProducto, Long idProveedor);
}
