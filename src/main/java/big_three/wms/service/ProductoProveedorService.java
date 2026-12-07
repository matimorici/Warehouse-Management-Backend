package big_three.wms.service;

import big_three.wms.dto.ProductoProveedorResponseDTO;
import big_three.wms.exception.NotFoundException;
import big_three.wms.model.Product;
import big_three.wms.model.ProductoProveedor;
import big_three.wms.model.Proveedor;
import big_three.wms.model.PurchaseOrder;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.ProductoProveedorRepository;
import big_three.wms.repository.ProveedorRepository;
import big_three.wms.repository.PurchaseOrderLineRepository;
import big_three.wms.security.CurrentUserProvider;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Proveedores de un producto: el principal ({@code producto.id_proveedor}) más los adicionales
 * ({@code producto_proveedor}). Ver docs/correcciones/13-proveedores-por-producto.md
 */
@Service
public class ProductoProveedorService {

    private final ProductRepository productRepository;
    private final ProveedorRepository proveedorRepository;
    private final ProductoProveedorRepository productoProveedorRepository;
    private final PurchaseOrderLineRepository purchaseOrderLineRepository;
    private final CurrentUserProvider currentUserProvider;

    public ProductoProveedorService(ProductRepository productRepository,
                                    ProveedorRepository proveedorRepository,
                                    ProductoProveedorRepository productoProveedorRepository,
                                    PurchaseOrderLineRepository purchaseOrderLineRepository,
                                    CurrentUserProvider currentUserProvider) {
        this.productRepository = productRepository;
        this.proveedorRepository = proveedorRepository;
        this.productoProveedorRepository = productoProveedorRepository;
        this.purchaseOrderLineRepository = purchaseOrderLineRepository;
        this.currentUserProvider = currentUserProvider;
    }

    /** Principal primero y después los adicionales activos. */
    // Transaccional para poder leer la razón social del proveedor principal, que es LAZY
    // (con open-in-view=false no hay sesión fuera del service).
    @Transactional
    public List<ProductoProveedorResponseDTO> findByProducto(Long idProducto) {
        Product producto = productoActivo(idProducto);
        List<ProductoProveedorResponseDTO> resultado = new ArrayList<>();
        Proveedor principal = producto.getProveedor();
        resultado.add(new ProductoProveedorResponseDTO(principal.getIdProveedor(), principal.getRazonSocial(), true));
        for (ProductoProveedor adicional : productoProveedorRepository.findByIdProducto(idProducto)) {
            proveedorRepository.findByIdProveedorAndFechaBajaIsNull(adicional.getIdProveedor())
                    .ifPresent(p -> resultado.add(
                            new ProductoProveedorResponseDTO(p.getIdProveedor(), p.getRazonSocial(), false)));
        }
        return resultado;
    }

    @Transactional
    public List<ProductoProveedorResponseDTO> agregar(Long idProducto, Long idProveedor) {
        Product producto = productoActivo(idProducto);
        if (!proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(idProveedor)) {
            throw new NotFoundException("Proveedor no encontrado");
        }
        if (producto.getProveedor().getIdProveedor().equals(idProveedor)) {
            throw new IllegalArgumentException("El proveedor ya es el proveedor principal del producto");
        }
        if (productoProveedorRepository.existsByIdProductoAndIdProveedor(idProducto, idProveedor)) {
            throw new IllegalArgumentException("El proveedor ya está asociado al producto");
        }
        ProductoProveedor asociacion = new ProductoProveedor();
        asociacion.setIdProducto(idProducto);
        asociacion.setIdProveedor(idProveedor);
        asociacion.setFechaAlta(LocalDateTime.now());
        asociacion.setIdUsuarioAlta(currentUserProvider.requireCurrentUserId());
        productoProveedorRepository.save(asociacion);
        return findByProducto(idProducto);
    }

    @Transactional
    public void quitar(Long idProducto, Long idProveedor) {
        Product producto = productoActivo(idProducto);
        if (producto.getProveedor().getIdProveedor().equals(idProveedor)) {
            throw new IllegalArgumentException(
                    "No se puede quitar el proveedor principal; cambiarlo editando el producto");
        }
        ProductoProveedor asociacion = productoProveedorRepository
                .findById(new ProductoProveedor.ProductoProveedorId(idProducto, idProveedor))
                .orElseThrow(() -> new NotFoundException("El proveedor no está asociado al producto"));
        // Si hay una orden pendiente de ese proveedor con este producto, la orden dejaría de
        // ser válida (no se podría editar). Primero hay que recibirla o darla de baja.
        if (purchaseOrderLineRepository.existsProductInActiveOrderOfSupplierWithStatus(
                idProducto, idProveedor, PurchaseOrder.Status.PENDIENTE)) {
            throw new IllegalArgumentException(
                    "No se puede quitar el proveedor: tiene órdenes de compra pendientes con este producto");
        }
        productoProveedorRepository.delete(asociacion);
    }

    private Product productoActivo(Long idProducto) {
        return productRepository.findByIdProductoAndFechaBajaIsNull(idProducto)
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));
    }
}
