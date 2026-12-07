package big_three.wms.service;

import big_three.wms.exception.DadoDeBajaException;
import big_three.wms.repository.ProductoReactivacionRepository;
import big_three.wms.model.ProductoReactivacion;
import big_three.wms.exception.ConflictException;
import big_three.wms.dto.ProductCreateDTO;
import big_three.wms.dto.ProductResponseDTO;
import big_three.wms.dto.StockResponseDTO;
import big_three.wms.dto.StockUpdateDTO;
import big_three.wms.model.Product;
import big_three.wms.model.Product.OrigenCodigoBarras;
import big_three.wms.model.Proveedor;
import big_three.wms.model.PurchaseOrder;
import big_three.wms.model.Stock;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.ProveedorRepository;
import big_three.wms.repository.PurchaseOrderLineRepository;
import big_three.wms.repository.StockRepository;
import big_three.wms.security.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProveedorRepository proveedorRepository;

    @Mock
    private StockRepository stockRepository;

    @Mock
    private PurchaseOrderLineRepository purchaseOrderLineRepository;

    @Mock
    private ProductoReactivacionRepository productoReactivacionRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @InjectMocks
    private ProductService productService;

    private Proveedor proveedor(Long id) {
        Proveedor proveedor = new Proveedor();
        proveedor.setIdProveedor(id);
        return proveedor;
    }

    private Stock stock(Long idProducto, int disponible, int pendiente) {
        Stock stock = new Stock();
        stock.setIdProducto(idProducto);
        stock.setFechaHora(LocalDateTime.now());
        stock.setCantidadDisponible(disponible);
        stock.setCantidadPendiente(pendiente);
        return stock;
    }

    private ProductCreateDTO dto(String codigoBarras, Integer disponible) {
        ProductCreateDTO dto = new ProductCreateDTO();
        dto.setNombreProducto("Producto Test");
        dto.setDescripcionProducto("Descripcion");
        dto.setCodigoBarras(codigoBarras);
        dto.setIdProveedor(1L);
        dto.setOrigenCodigoBarras("FABRICANTE");
        dto.setCantidadDisponible(disponible);
        return dto;
    }

    private Product savedProductMock(Long id, String codigoBarras) {
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setIdProducto(id);
            return p;
        });
        when(stockRepository.save(any(Stock.class))).thenAnswer(inv -> inv.getArgument(0));
        Product product = new Product();
        product.setIdProducto(id);
        product.setNombreProducto("Producto Test");
        product.setDescripcionProducto("Descripcion");
        product.setCodigoBarras(codigoBarras);
        product.setProveedor(proveedor(1L));
        product.setOrigenCodigoBarras(OrigenCodigoBarras.FABRICANTE);
        return product;
    }

    @Test
    void create_withBarcode_setsFabricanteAndStock() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.findByCodigoBarras("779123")).thenReturn(Optional.empty());
        savedProductMock(3L, "779123");

        ProductResponseDTO response = productService.create(dto("779123", null));

        assertEquals(3L, response.getIdProducto());
        assertEquals("779123", response.getCodigoBarras());
        assertEquals(OrigenCodigoBarras.FABRICANTE.name(), response.getOrigenCodigoBarras());
        assertEquals(0, response.getCantidadDisponible());
        assertEquals(0, response.getCantidadPendiente());

        ArgumentCaptor<Stock> captor = ArgumentCaptor.forClass(Stock.class);
        verify(stockRepository).save(captor.capture());
        assertEquals(3L, captor.getValue().getIdProducto());
        assertEquals(0, captor.getValue().getCantidadDisponible());
        assertNotNull(captor.getValue().getFechaHora());
    }

    @Test
    void create_withBarcode_setsProvidedDisponibleAndZeroPendiente() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.findByCodigoBarras("779123")).thenReturn(Optional.empty());
        savedProductMock(3L, "779123");

        ProductResponseDTO response = productService.create(dto("779123", 10));

        assertEquals(10, response.getCantidadDisponible());
        // Pendiente no se carga a mano: un producto nuevo arranca en 0.
        assertEquals(0, response.getCantidadPendiente());
    }

    @Test
    void create_blankBarcode_generatesInternalCode() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.obtenerSiguienteSecuencia()).thenReturn(42L);
        savedProductMock(3L, "INT-000042");

        ProductResponseDTO response = productService.create(dto("", null));

        assertEquals("INT-000042", response.getCodigoBarras());
        assertEquals(OrigenCodigoBarras.INTERNO.name(), response.getOrigenCodigoBarras());
    }

    @Test
    void create_nullBarcode_generatesInternalCode() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.obtenerSiguienteSecuencia()).thenReturn(7L);
        savedProductMock(3L, "INT-000007");

        ProductResponseDTO response = productService.create(dto(null, null));

        assertEquals("INT-000007", response.getCodigoBarras());
        assertEquals(OrigenCodigoBarras.INTERNO.name(), response.getOrigenCodigoBarras());
    }

    @Test
    void create_duplicateBarcode_throws() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.findByCodigoBarras("779123")).thenReturn(Optional.of(activeProduct(5L)));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> productService.create(dto("779123", null)));

        assertTrue(ex.getMessage().contains("779123"));
        verify(productRepository, never()).save(any());
    }

    @Test
    void create_barcodeOfDeletedProduct_throwsWithIdToReactivate() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        Product borrado = activeProduct(5L);
        borrado.setFechaBaja(LocalDateTime.of(2026, 3, 1, 10, 0));
        when(productRepository.findByCodigoBarras("779123")).thenReturn(Optional.of(borrado));

        DadoDeBajaException ex = assertThrows(DadoDeBajaException.class,
                () -> productService.create(dto("779123", null)));

        assertEquals("PRODUCTO_DADO_DE_BAJA", ex.getCodigo());
        assertEquals("idProducto", ex.getCampoId());
        assertEquals(5L, ex.getId());
        verify(productRepository, never()).save(any());
    }

    @Test
    void create_proveedorNotFound_throws() {
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> productService.create(dto("779123", null)));

        assertEquals("Proveedor no encontrado", ex.getMessage());
    }

    @Test
    void update_newBarcode_setsFabricanteAndUpdatesStock() {
        Product existing = new Product();
        existing.setIdProducto(1L);
        existing.setCodigoBarras("old");
        existing.setOrigenCodigoBarras(OrigenCodigoBarras.INTERNO);
        existing.setProveedor(proveedor(1L));
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(existing));
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.existsByCodigoBarras("new")).thenReturn(false);
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 5, 3)));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockRepository.save(any(Stock.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponseDTO response = productService.update(1L, dto("new", 9));

        assertEquals("new", response.getCodigoBarras());
        assertEquals(OrigenCodigoBarras.FABRICANTE.name(), response.getOrigenCodigoBarras());
        assertEquals(9, response.getCantidadDisponible());
        // La edición del producto no toca la cantidad pendiente.
        assertEquals(3, response.getCantidadPendiente());
    }

    @Test
    void update_blankBarcode_keepsExistingBarcode() {
        Product existing = new Product();
        existing.setIdProducto(1L);
        existing.setCodigoBarras("old");
        existing.setOrigenCodigoBarras(OrigenCodigoBarras.FABRICANTE);
        existing.setProveedor(proveedor(1L));
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(existing));
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 5, 3)));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockRepository.save(any(Stock.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponseDTO response = productService.update(1L, dto(null, null));

        assertEquals("old", response.getCodigoBarras());
        assertEquals(OrigenCodigoBarras.FABRICANTE.name(), response.getOrigenCodigoBarras());
        verify(productRepository, never()).existsByCodigoBarras(any());
    }

    @Test
    void update_duplicateBarcode_throws() {
        Product existing = new Product();
        existing.setIdProducto(1L);
        existing.setCodigoBarras("old");
        existing.setProveedor(proveedor(1L));
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(existing));
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(productRepository.existsByCodigoBarras("taken")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> productService.update(1L, dto("taken", null)));
        verify(productRepository, never()).save(any());
    }

    @Test
    void update_missingStock_upsertsWithZeros() {
        Product existing = new Product();
        existing.setIdProducto(1L);
        existing.setCodigoBarras("old");
        existing.setProveedor(proveedor(1L));
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(existing));
        when(proveedorRepository.findByIdProveedorAndFechaBajaIsNull(1L)).thenReturn(Optional.of(proveedor(1L)));
        when(stockRepository.findById(1L)).thenReturn(Optional.empty());
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponseDTO response = productService.update(1L, dto(null, 6));

        ArgumentCaptor<Stock> captor = ArgumentCaptor.forClass(Stock.class);
        verify(stockRepository).save(captor.capture());
        assertEquals(1L, captor.getValue().getIdProducto());
        assertEquals(6, captor.getValue().getCantidadDisponible());
        assertEquals(0, captor.getValue().getCantidadPendiente());
        assertEquals(6, response.getCantidadDisponible());
    }

    private Product activeProduct(Long id) {
        Product product = new Product();
        product.setIdProducto(id);
        product.setCodigoBarras("779123");
        product.setProveedor(proveedor(1L));
        product.setOrigenCodigoBarras(OrigenCodigoBarras.FABRICANTE);
        return product;
    }

    @Test
    void deleteById_notFound_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> productService.deleteById(99L));
        verify(productRepository, never()).save(any());
        verify(productRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_deletedProductIsTreatedAsNotFound() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class, () -> productService.deleteById(1L));

        assertEquals("Producto no encontrado para eliminar", ex.getMessage());
        verify(productRepository, never()).save(any());
        verify(productRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_withAvailableStock_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(activeProduct(1L)));
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 5, 0)));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> productService.deleteById(1L));

        assertEquals("No se puede dar de baja un producto con stock disponible", ex.getMessage());
        verify(productRepository, never()).save(any());
        verify(productRepository, never()).deleteById(any());
        verify(stockRepository, never()).delete(any());
        verify(currentUserProvider, never()).requireCurrentUserId();
    }

    @Test
    void deleteById_withZeroAvailableStock_setsFechaBajaAndSaves() {
        Product product = activeProduct(1L);
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(product));
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 0, 7)));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(2L);

        productService.deleteById(1L);

        assertNotNull(product.getFechaBaja());
        assertEquals(2L, product.getIdUsuarioBaja());
        verify(productRepository).save(product);
        verify(productRepository, never()).deleteById(any());
        verify(stockRepository, never()).delete(any());
    }

    @Test
    void deleteById_inPendingPurchaseOrder_throws() {
        Product product = activeProduct(1L);
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(product));
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 0, 0)));
        when(purchaseOrderLineRepository.existsProductInActiveOrderWithStatus(1L, PurchaseOrder.Status.PENDIENTE))
                .thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> productService.deleteById(1L));

        assertTrue(ex.getMessage().contains("órdenes de compra pendientes"));
        assertNull(product.getFechaBaja());
        verify(productRepository, never()).save(any());
    }

    @Test
    void deleteById_noStockRow_treatsStockAsZeroAndAllowsDelete() {
        Product product = activeProduct(1L);
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.of(product));
        when(stockRepository.findById(1L)).thenReturn(Optional.empty());
        when(currentUserProvider.requireCurrentUserId()).thenReturn(2L);

        productService.deleteById(1L);

        assertNotNull(product.getFechaBaja());
        assertEquals(2L, product.getIdUsuarioBaja());
        verify(productRepository).save(product);
        verify(productRepository, never()).deleteById(any());
        verify(stockRepository, never()).delete(any());
    }

    @Test
    void ajustarStock_appliesDeltasWithSingleAtomicUpdate() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(true);
        when(stockRepository.ajustarCantidades(eq(1L), eq(-2), eq(2), any(LocalDateTime.class))).thenReturn(1);

        productService.ajustarStock(1L, -2, 2);

        verify(stockRepository).ajustarCantidades(eq(1L), eq(-2), eq(2), any(LocalDateTime.class));
        // Sin lectura previa ni save: el cálculo lo hace la base en el UPDATE.
        verify(stockRepository, never()).findById(any());
        verify(stockRepository, never()).save(any());
    }

    @Test
    void ajustarStock_negativeDisponible_throws() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(true);
        when(stockRepository.ajustarCantidades(eq(1L), eq(-2), eq(2), any(LocalDateTime.class))).thenReturn(0);
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 1, 0)));

        ConflictException ex = assertThrows(ConflictException.class, () -> productService.ajustarStock(1L, -2, 2));

        assertTrue(ex.getMessage().contains("Stock disponible insuficiente"));
        verify(stockRepository, never()).save(any());
    }

    @Test
    void ajustarStock_negativePendiente_throws() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(true);
        when(stockRepository.ajustarCantidades(eq(1L), eq(3), eq(-3), any(LocalDateTime.class))).thenReturn(0);
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 0, 1)));

        ConflictException ex = assertThrows(ConflictException.class, () -> productService.ajustarStock(1L, 3, -3));

        assertTrue(ex.getMessage().contains("Stock pendiente insuficiente"));
    }

    @Test
    void ajustarStock_missingStock_throws() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(true);
        when(stockRepository.ajustarCantidades(eq(1L), eq(-1), eq(1), any(LocalDateTime.class))).thenReturn(0);
        when(stockRepository.findById(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class, () -> productService.ajustarStock(1L, -1, 1));

        assertTrue(ex.getMessage().contains("Stock no encontrado"));
    }

    @Test
    void revertirStock_deletedProduct_stillAppliesUpdate() {
        when(stockRepository.ajustarCantidades(eq(1L), eq(3), eq(-3), any(LocalDateTime.class))).thenReturn(1);

        productService.revertirStock(1L, 3, -3);

        // No consulta si el producto está activo: una orden vieja tiene que poder revertirse.
        verify(productRepository, never()).existsByIdProductoAndFechaBajaIsNull(any());
        verify(stockRepository).ajustarCantidades(eq(1L), eq(3), eq(-3), any(LocalDateTime.class));
    }

    @Test
    void ajustarStock_deletedProduct_throwsProductoNoEncontrado() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(false);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> productService.ajustarStock(1L, -1, 1));

        assertEquals("Producto no encontrado", ex.getMessage());
        verify(stockRepository, never()).ajustarCantidades(any(), anyInt(), anyInt(), any());
    }

    @Test
    void findStockByIdProducto_missing_throws() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(true);
        when(stockRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> productService.findStockByIdProducto(1L));
    }

    @Test
    void findStockByIdProducto_deletedProduct_throws() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(false);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> productService.findStockByIdProducto(1L));

        assertEquals("Producto no encontrado", ex.getMessage());
        verify(stockRepository, never()).findById(any());
    }

    @Test
    void updateStock_appliesOnlyProvidedFields() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(true);
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 5, 3)));
        when(stockRepository.save(any(Stock.class))).thenAnswer(inv -> inv.getArgument(0));
        StockUpdateDTO dto = new StockUpdateDTO();
        dto.setCantidadDisponible(9);

        StockResponseDTO response = productService.updateStock(1L, dto);

        assertEquals(9, response.getCantidadDisponible());
        assertEquals(3, response.getCantidadPendiente());
    }

    @Test
    void updateStock_deletedProduct_throws() {
        when(productRepository.existsByIdProductoAndFechaBajaIsNull(1L)).thenReturn(false);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> productService.updateStock(1L, new StockUpdateDTO()));

        assertEquals("Producto no encontrado", ex.getMessage());
        verify(stockRepository, never()).findById(any());
    }

    @Test
    void findAll_includesStockAndOnlyActiveProducts() {
        when(productRepository.findByFechaBajaIsNull()).thenReturn(List.of(activeProduct(1L)));
        when(stockRepository.findAllById(List.of(1L))).thenReturn(List.of(stock(1L, 5, 3)));

        List<ProductResponseDTO> response = productService.findAll();

        assertEquals(1, response.size());
        assertEquals(5, response.get(0).getCantidadDisponible());
        assertEquals(3, response.get(0).getCantidadPendiente());
        verify(productRepository).findByFechaBajaIsNull();
        verify(productRepository, never()).findAll();
        verify(stockRepository, never()).findAll();
        verify(stockRepository, never()).findById(any());
    }

    @Test
    void findById_notFound_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> productService.findById(99L));
    }

    @Test
    void findById_deletedProduct_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class, () -> productService.findById(1L));

        assertEquals("Producto no encontrado", ex.getMessage());
    }

    @Test
    void update_deletedProduct_throws() {
        when(productRepository.findByIdProductoAndFechaBajaIsNull(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> productService.update(1L, dto(null, null)));

        assertEquals("Producto no encontrado", ex.getMessage());
        verify(productRepository, never()).save(any());
    }

    private Product deletedProduct(Long id, Proveedor proveedor) {
        Product product = activeProduct(id);
        product.setProveedor(proveedor);
        product.setFechaBaja(LocalDateTime.of(2026, 3, 1, 10, 0));
        product.setIdUsuarioBaja(2L);
        return product;
    }

    @Test
    void reactivar_deletedProduct_clearsBajaAndRecordsHistory() {
        Product product = deletedProduct(1L, proveedor(1L));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(7L);
        when(stockRepository.findById(1L)).thenReturn(Optional.of(stock(1L, 0, 0)));

        ProductResponseDTO response = productService.reactivar(1L);

        assertEquals(1L, response.getIdProducto());
        assertNull(product.getFechaBaja());
        assertNull(product.getIdUsuarioBaja());
        verify(productRepository).save(product);
        ArgumentCaptor<ProductoReactivacion> captor = ArgumentCaptor.forClass(ProductoReactivacion.class);
        verify(productoReactivacionRepository).save(captor.capture());
        assertEquals(1L, captor.getValue().getIdProducto());
        assertEquals(LocalDateTime.of(2026, 3, 1, 10, 0), captor.getValue().getFechaBajaAnterior());
        assertEquals(2L, captor.getValue().getIdUsuarioBajaAnterior());
        assertEquals(7L, captor.getValue().getIdUsuarioReactivacion());
    }

    @Test
    void reactivar_activeProduct_throws() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(activeProduct(1L)));

        assertThrows(IllegalArgumentException.class, () -> productService.reactivar(1L));
        verify(productoReactivacionRepository, never()).save(any());
    }

    @Test
    void reactivar_withDeletedSupplier_throws() {
        Proveedor proveedorBorrado = proveedor(1L);
        proveedorBorrado.setFechaBaja(LocalDateTime.of(2026, 2, 1, 0, 0));
        when(productRepository.findById(1L)).thenReturn(Optional.of(deletedProduct(1L, proveedorBorrado)));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> productService.reactivar(1L));

        assertTrue(ex.getMessage().contains("proveedor"));
        verify(productRepository, never()).save(any());
        verify(productoReactivacionRepository, never()).save(any());
    }
}
