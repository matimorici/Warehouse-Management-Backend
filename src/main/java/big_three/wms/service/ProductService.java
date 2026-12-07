package big_three.wms.service;

import big_three.wms.exception.DadoDeBajaException;
import big_three.wms.repository.ProductoReactivacionRepository;
import big_three.wms.model.ProductoReactivacion;
import big_three.wms.exception.ConflictException;
import big_three.wms.exception.NotFoundException;
import big_three.wms.model.Product;
import big_three.wms.model.PurchaseOrder;
import big_three.wms.model.Product.OrigenCodigoBarras;
import big_three.wms.model.Proveedor;
import big_three.wms.model.Stock;
import big_three.wms.dto.ProductCreateDTO;
import big_three.wms.dto.ProductResponseDTO;
import big_three.wms.dto.StockResponseDTO;
import big_three.wms.dto.StockUpdateDTO;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.ProveedorRepository;
import big_three.wms.repository.PurchaseOrderLineRepository;
import big_three.wms.repository.StockRepository;
import big_three.wms.security.CurrentUserProvider;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProveedorRepository proveedorRepository;
    private final StockRepository stockRepository;
    private final PurchaseOrderLineRepository purchaseOrderLineRepository;
    private final ProductoReactivacionRepository productoReactivacionRepository;
    private final CurrentUserProvider currentUserProvider;

    public ProductService(ProductRepository productRepository,
                          ProveedorRepository proveedorRepository,
                          StockRepository stockRepository,
                          PurchaseOrderLineRepository purchaseOrderLineRepository,
                          ProductoReactivacionRepository productoReactivacionRepository,
                          CurrentUserProvider currentUserProvider) {
        this.productRepository = productRepository;
        this.proveedorRepository = proveedorRepository;
        this.stockRepository = stockRepository;
        this.purchaseOrderLineRepository = purchaseOrderLineRepository;
        this.productoReactivacionRepository = productoReactivacionRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public ProductResponseDTO create(ProductCreateDTO dto) {
        Proveedor proveedor = proveedorRepository.findByIdProveedorAndFechaBajaIsNull(dto.getIdProveedor())
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado"));

        String codigoBarras;
        OrigenCodigoBarras origen;

        if (dto.getCodigoBarras() != null && !dto.getCodigoBarras().isBlank()) {
            productRepository.findByCodigoBarras(dto.getCodigoBarras()).ifPresent(existente -> {
                // Dado de baja: ofrecer reactivarlo (409 con el id) en vez de crear otro.
                if (existente.getFechaBaja() != null) {
                    throw DadoDeBajaException.producto(existente.getIdProducto(), dto.getCodigoBarras());
                }
                throw new IllegalArgumentException(
                        "Ya existe un producto con ese código de barras: " + dto.getCodigoBarras());
            });
            codigoBarras = dto.getCodigoBarras();
            origen = OrigenCodigoBarras.FABRICANTE;
        } else {
            codigoBarras = generarCodigoInterno();
            origen = OrigenCodigoBarras.INTERNO;
        }
        Product p = new Product();
        p.setNombreProducto(dto.getNombreProducto());
        p.setDescripcionProducto(dto.getDescripcionProducto());
        p.setCodigoBarras(codigoBarras);
        p.setProveedor(proveedor);
        p.setOrigenCodigoBarras(origen);
        Product savedProduct = productRepository.save(p);

        Stock stock = new Stock();
        stock.setIdProducto(savedProduct.getIdProducto());
        stock.setFechaHora(LocalDateTime.now());
        stock.setCantidadDisponible(dto.getCantidadDisponible() != null ? dto.getCantidadDisponible() : 0);
        // Un producto nuevo no tiene órdenes de compra: no hay nada pendiente de recibir.
        stock.setCantidadPendiente(0);
        stockRepository.save(stock);

        return convertToResponseDTO(savedProduct, stock);
    }

    @Transactional
    public ProductResponseDTO update(Long id, ProductCreateDTO dto) {
        Product p = productRepository.findByIdProductoAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));
        Proveedor proveedor = proveedorRepository.findByIdProveedorAndFechaBajaIsNull(dto.getIdProveedor())
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado"));

        if (dto.getCodigoBarras() != null && !dto.getCodigoBarras().isBlank()) {
            if (!p.getCodigoBarras().equals(dto.getCodigoBarras()) &&
                    productRepository.existsByCodigoBarras(dto.getCodigoBarras())) {
                throw new IllegalArgumentException(
                        "Ya existe un producto con ese código de barras (puede estar dado de baja): "
                                + dto.getCodigoBarras());
            }
            p.setCodigoBarras(dto.getCodigoBarras());
            p.setOrigenCodigoBarras(OrigenCodigoBarras.FABRICANTE);
        }
        p.setNombreProducto(dto.getNombreProducto());
        p.setDescripcionProducto(dto.getDescripcionProducto());
        p.setProveedor(proveedor);
        if (dto.getOrigenCodigoBarras() != null) {
            p.setOrigenCodigoBarras(OrigenCodigoBarras.valueOf(dto.getOrigenCodigoBarras()));
        }
        productRepository.save(p);

        Stock stock = stockRepository.findById(id).orElseGet(() -> {
            Stock s = new Stock();
            s.setIdProducto(id);
            s.setFechaHora(LocalDateTime.now());
            s.setCantidadDisponible(0);
            s.setCantidadPendiente(0);
            return s;
        });
        if (dto.getCantidadDisponible() != null) {
            stock.setCantidadDisponible(dto.getCantidadDisponible());
        }
        stock.setFechaHora(LocalDateTime.now());
        stockRepository.save(stock);

        return convertToResponseDTO(p, stock);
    }

    private ProductResponseDTO convertToResponseDTO(Product product, Stock stock) {
        ProductResponseDTO response = new ProductResponseDTO();
        response.setIdProducto(product.getIdProducto());
        response.setNombreProducto(product.getNombreProducto());
        response.setDescripcionProducto(product.getDescripcionProducto());
        response.setCodigoBarras(product.getCodigoBarras());
        response.setIdProveedor(product.getProveedor().getIdProveedor());
        response.setOrigenCodigoBarras(product.getOrigenCodigoBarras().name());
        if (stock != null) {
            response.setCantidadDisponible(stock.getCantidadDisponible());
            response.setCantidadPendiente(stock.getCantidadPendiente());
            response.setStockFechaHora(stock.getFechaHora());
        }
        return response;
    }

    private String generarCodigoInterno() {
        Long siguiente = productRepository.obtenerSiguienteSecuencia();
        return String.format("INT-%06d", siguiente);
    }

    public List<ProductResponseDTO> findAll() {
        List<Product> activos = productRepository.findByFechaBajaIsNull();
        // Solo el stock de los productos que se van a mostrar (antes traía también el de los
        // dados de baja). Siguen siendo 2 consultas en total, sin N+1.
        List<Long> ids = activos.stream().map(Product::getIdProducto).toList();
        Map<Long, Stock> stockById = stockRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Stock::getIdProducto, stock -> stock));
        return activos.stream()
                .map(p -> convertToResponseDTO(p, stockById.get(p.getIdProducto())))
                .collect(Collectors.toList());
    }

    public ProductResponseDTO findById(Long id) {
        Product p = productRepository.findByIdProductoAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));
        Stock stock = stockRepository.findById(id).orElse(null);
        return convertToResponseDTO(p, stock);
    }

    @Transactional
    public void deleteById(Long id) {
        Product p = productRepository.findByIdProductoAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Producto no encontrado para eliminar"));

        Stock stock = stockRepository.findById(id).orElse(null);
        if (stock != null && stock.getCantidadDisponible() > 0) {
            throw new IllegalArgumentException("No se puede dar de baja un producto con stock disponible");
        }
        // Si se espera recibirlo, la orden quedaría trabada: receive() exige producto activo.
        if (purchaseOrderLineRepository.existsProductInActiveOrderWithStatus(id, PurchaseOrder.Status.PENDIENTE)) {
            throw new IllegalArgumentException(
                    "No se puede dar de baja un producto incluido en órdenes de compra pendientes");
        }

        p.setFechaBaja(LocalDateTime.now());
        p.setIdUsuarioBaja(currentUserProvider.requireCurrentUserId());
        productRepository.save(p);
    }

    /**
     * Vuelve a activar un producto dado de baja. Guarda antes la baja que se deshace en
     * producto_reactivacion. El proveedor principal tiene que estar activo (si no, no se
     * le podría comprar ni editar el producto). El stock se conserva tal como quedó.
     */
    @Transactional
    public ProductResponseDTO reactivar(Long id) {
        Product p = productRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));
        if (p.getFechaBaja() == null) {
            throw new IllegalArgumentException("El producto ya está activo");
        }
        if (p.getProveedor().getFechaBaja() != null) {
            throw new IllegalArgumentException(
                    "El proveedor principal del producto está dado de baja: reactivarlo primero");
        }

        ProductoReactivacion registro = new ProductoReactivacion();
        registro.setIdProducto(id);
        registro.setFechaBajaAnterior(p.getFechaBaja());
        registro.setIdUsuarioBajaAnterior(p.getIdUsuarioBaja());
        registro.setFechaReactivacion(LocalDateTime.now());
        registro.setIdUsuarioReactivacion(currentUserProvider.requireCurrentUserId());
        productoReactivacionRepository.save(registro);

        p.setFechaBaja(null);
        p.setIdUsuarioBaja(null);
        productRepository.save(p);
        return convertToResponseDTO(p, stockRepository.findById(id).orElse(null));
    }

    /**
     * Aplica un movimiento nuevo de stock (crear/editar un retiro, recibir una compra).
     * Exige que el producto esté activo: no se opera sobre productos dados de baja.
     */
    @Transactional
    public void ajustarStock(Long idProducto, int deltaDisponible, int deltaPendiente) {
        if (!productRepository.existsByIdProductoAndFechaBajaIsNull(idProducto)) {
            throw new NotFoundException("Producto no encontrado");
        }
        aplicarAjuste(idProducto, deltaDisponible, deltaPendiente);
    }

    /**
     * Deshace un movimiento que ya se había aplicado (editar o dar de baja una orden).
     * No exige que el producto siga activo: si se dio de baja después, la orden igual tiene
     * que poder revertirse, si no queda trabada para siempre.
     */
    @Transactional
    public void revertirStock(Long idProducto, int deltaDisponible, int deltaPendiente) {
        aplicarAjuste(idProducto, deltaDisponible, deltaPendiente);
    }

    private void aplicarAjuste(Long idProducto, int deltaDisponible, int deltaPendiente) {
        // Un único UPDATE atómico en lugar de leer, modificar en Java y guardar: así dos
        // operaciones concurrentes sobre el mismo producto no se pisan.
        int filas = stockRepository.ajustarCantidades(
                idProducto, deltaDisponible, deltaPendiente, LocalDateTime.now());
        if (filas == 0) {
            throw motivoAjusteRechazado(idProducto, deltaDisponible);
        }
    }

    // Solo se ejecuta cuando el UPDATE no aplicó: lee la fila para explicar por qué.
    private RuntimeException motivoAjusteRechazado(Long idProducto, int deltaDisponible) {
        Stock stock = stockRepository.findById(idProducto).orElse(null);
        if (stock == null) {
            return new NotFoundException("Stock no encontrado para producto " + idProducto);
        }
        if (stock.getCantidadDisponible() + deltaDisponible < 0) {
            return new ConflictException("Stock disponible insuficiente para producto " + idProducto);
        }
        return new ConflictException("Stock pendiente insuficiente para producto " + idProducto);
    }

    public StockResponseDTO findStockByIdProducto(Long idProducto) {
        if (!productRepository.existsByIdProductoAndFechaBajaIsNull(idProducto)) {
            throw new NotFoundException("Producto no encontrado");
        }
        Stock stock = stockRepository.findById(idProducto)
                .orElseThrow(() -> new NotFoundException("Stock no encontrado para producto " + idProducto));
        return new StockResponseDTO(stock.getIdProducto(), stock.getFechaHora(),
                stock.getCantidadDisponible(), stock.getCantidadPendiente());
    }

    @Transactional
    public StockResponseDTO updateStock(Long idProducto, StockUpdateDTO dto) {
        if (!productRepository.existsByIdProductoAndFechaBajaIsNull(idProducto)) {
            throw new NotFoundException("Producto no encontrado");
        }
        Stock stock = stockRepository.findById(idProducto)
                .orElseThrow(() -> new NotFoundException("Stock no encontrado para producto " + idProducto));
        if (dto.getCantidadDisponible() != null) {
            stock.setCantidadDisponible(dto.getCantidadDisponible());
        }
        stock.setFechaHora(LocalDateTime.now());
        stockRepository.save(stock);
        return new StockResponseDTO(stock.getIdProducto(), stock.getFechaHora(),
                stock.getCantidadDisponible(), stock.getCantidadPendiente());
    }
}