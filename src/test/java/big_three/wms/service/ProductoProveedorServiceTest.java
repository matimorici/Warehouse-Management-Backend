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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductoProveedorServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProveedorRepository proveedorRepository;

    @Mock
    private ProductoProveedorRepository productoProveedorRepository;

    @Mock
    private PurchaseOrderLineRepository purchaseOrderLineRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private ProductoProveedorService service;

    private Proveedor proveedor(Long id, String razonSocial) {
        Proveedor proveedor = new Proveedor();
        proveedor.setIdProveedor(id);
        proveedor.setRazonSocial(razonSocial);
        return proveedor;
    }

    private Product producto(Long id, Proveedor principal) {
        Product producto = new Product();
        producto.setIdProducto(id);
        producto.setProveedor(principal);
        return producto;
    }

    private ProductoProveedor asociacion(Long idProducto, Long idProveedor) {
        ProductoProveedor asociacion = new ProductoProveedor();
        asociacion.setIdProducto(idProducto);
        asociacion.setIdProveedor(idProveedor);
        return asociacion;
    }

    @Test
    void findByProducto_returnsPrincipalFirstThenAdditionalActive() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(productoProveedorRepository.findByIdProducto(1L))
                .thenReturn(List.of(asociacion(1L, 20L), asociacion(1L, 30L)));
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(20L))
                .thenReturn(Optional.of(proveedor(20L, "Otro SRL")));
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(30L)).thenReturn(Optional.empty());

        List<ProductoProveedorResponseDTO> result = service.findByProducto(1L);

        assertEquals(2, result.size());
        assertEquals(10L, result.get(0).getIdProveedor());
        assertTrue(result.get(0).isPrincipal());
        assertEquals(20L, result.get(1).getIdProveedor());
        assertFalse(result.get(1).isPrincipal());
    }

    @Test
    void agregar_savesAssociationWithSessionUser() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(20L)).thenReturn(true);
        when(productoProveedorRepository.existsByIdProductoAndIdProveedor(1L, 20L)).thenReturn(false);
        when(currentUserProvider.requireCurrentUserId()).thenReturn(5L);

        service.agregar(1L, 20L);

        ArgumentCaptor<ProductoProveedor> captor = ArgumentCaptor.forClass(ProductoProveedor.class);
        verify(productoProveedorRepository).save(captor.capture());
        assertEquals(1L, captor.getValue().getIdProducto());
        assertEquals(20L, captor.getValue().getIdProveedor());
        assertEquals(5L, captor.getValue().getIdUsuarioAlta());
        assertNotNull(captor.getValue().getFechaAlta());
    }

    @Test
    void agregar_principalSupplier_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(10L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.agregar(1L, 10L));
        verify(productoProveedorRepository, never()).save(any());
    }

    @Test
    void agregar_alreadyAssociated_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(20L)).thenReturn(true);
        when(productoProveedorRepository.existsByIdProductoAndIdProveedor(1L, 20L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.agregar(1L, 20L));
        verify(productoProveedorRepository, never()).save(any());
    }

    @Test
    void agregar_unknownSupplier_throwsNotFound() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(99L)).thenReturn(false);

        assertThrows(NotFoundException.class, () -> service.agregar(1L, 99L));
    }

    @Test
    void quitar_principalSupplier_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));

        assertThrows(IllegalArgumentException.class, () -> service.quitar(1L, 10L));
        verify(productoProveedorRepository, never()).delete(any());
    }

    @Test
    void quitar_withPendingOrders_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(productoProveedorRepository.findById(new ProductoProveedor.ProductoProveedorId(1L, 20L)))
                .thenReturn(Optional.of(asociacion(1L, 20L)));
        when(purchaseOrderLineRepository.existsProductInActiveOrderOfSupplierWithStatus(
                1L, 20L, PurchaseOrder.Status.PENDIENTE)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.quitar(1L, 20L));
        verify(productoProveedorRepository, never()).delete(any());
    }

    @Test
    void quitar_deletesAssociation() {
        ProductoProveedor existente = asociacion(1L, 20L);
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L))
                .thenReturn(Optional.of(producto(1L, proveedor(10L, "Principal SA"))));
        when(productoProveedorRepository.findById(new ProductoProveedor.ProductoProveedorId(1L, 20L)))
                .thenReturn(Optional.of(existente));

        service.quitar(1L, 20L);

        verify(productoProveedorRepository).delete(existente);
    }
}
