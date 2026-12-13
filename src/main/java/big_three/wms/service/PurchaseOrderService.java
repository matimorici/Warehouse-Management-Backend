package big_three.wms.service;

import big_three.wms.exception.ProductoSinProveedorException;
import big_three.wms.exception.ConflictException;
import big_three.wms.exception.NotFoundException;
import big_three.wms.dto.PurchaseOrderCreateDTO;
import big_three.wms.dto.PurchaseOrderLineCreateDTO;
import big_three.wms.dto.PurchaseOrderLineResponseDTO;
import big_three.wms.dto.PurchaseOrderResponseDTO;
import big_three.wms.model.PurchaseOrder;
import big_three.wms.model.PurchaseOrderLine;
import big_three.wms.repository.PurchaseOrderLineRepository;
import big_three.wms.repository.PurchaseOrderRepository;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.ProveedorRepository;
import big_three.wms.security.CurrentUserProvider;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PurchaseOrderService {
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderLineRepository purchaseOrderLineRepository;
    private final ProveedorRepository proveedorRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final CurrentUserProvider currentUserProvider;

    public PurchaseOrderService(PurchaseOrderRepository purchaseOrderRepository,
                            PurchaseOrderLineRepository purchaseOrderLineRepository,
                            ProveedorRepository proveedorRepository,
                            ProductRepository productRepository,
                            ProductService productService,
                            CurrentUserProvider currentUserProvider) {
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.purchaseOrderLineRepository = purchaseOrderLineRepository;
        this.proveedorRepository = proveedorRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public PurchaseOrderResponseDTO create(PurchaseOrderCreateDTO dto) {
        rechazarProductosRepetidos(dto.getLines(), PurchaseOrderLineCreateDTO::getIdProduct);
        if (!proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(dto.getIdSupplier())) {
            throw new NotFoundException("Proveedor no encontrado");
        }
        for (PurchaseOrderLineCreateDTO line : dto.getLines()) {
            if (!productRepository.existsByIdProductoAndFechaBajaIsNull(line.getIdProduct())) {
                throw new NotFoundException("Producto no encontrado: " + line.getIdProduct());
            }
            // Solo se le compra a un proveedor lo que vende (principal o adicional).
            if (!productRepository.isSoldBySupplier(line.getIdProduct(), dto.getIdSupplier())) {
                throw new ProductoSinProveedorException(line.getIdProduct(), dto.getIdSupplier());
            }
        }

        PurchaseOrder order = new PurchaseOrder();
        order.setIdSupplier(dto.getIdSupplier());
        order.setDateTime(LocalDateTime.now());
        order.setStatus(PurchaseOrder.Status.PENDIENTE);
        PurchaseOrder savedOrder = purchaseOrderRepository.save(order);

        purchaseOrderLineRepository.saveAll(nuevasLineas(savedOrder.getIdPurchaseOrder(), dto.getLines()));

        // Lo pedido y todavía no recibido es cantidad pendiente.
        for (PurchaseOrderLineCreateDTO line : porProducto(dto.getLines(), PurchaseOrderLineCreateDTO::getIdProduct)) {
            productService.ajustarStock(line.getIdProduct(), 0, line.getAmount());
        }

        return buildResponse(savedOrder);
    }

    public List<PurchaseOrderResponseDTO> findAllSummaries() {
        return purchaseOrderRepository.findByDeletedDateTimeIsNull()
                .stream()
                .map(this::buildSummary)
                .collect(Collectors.toList());
    }

    public PurchaseOrderResponseDTO findById(Long id) {
        return buildResponse(findActiveOrThrow(id));
    }

    @Transactional
    public PurchaseOrderResponseDTO receive(Long id) {
        PurchaseOrder purchaseOrder = findActiveOrThrow(id);

        if (purchaseOrder.getStatus() == PurchaseOrder.Status.RECIBIDA) {
            throw new IllegalArgumentException("La orden ya fue recibida");
        }
        if (purchaseOrder.getStatus() == PurchaseOrder.Status.CANCELADA) {
            throw new ConflictException("No se puede recibir una orden cancelada");
        }

        for (PurchaseOrderLine orderLine : porProducto(purchaseOrderLineRepository.findByIdPurchaseOrder(id), PurchaseOrderLine::getIdProduct)) {
            // Al recibir, las unidades pasan de pendiente a disponible.
            productService.ajustarStock(orderLine.getIdProduct(), orderLine.getAmount(), -orderLine.getAmount());
        }

        purchaseOrder.setStatus(PurchaseOrder.Status.RECIBIDA);
        purchaseOrder.setReceivedDateTime(LocalDateTime.now());
        purchaseOrderRepository.save(purchaseOrder);

        return buildResponse(purchaseOrder);
    }

    @Transactional
    public PurchaseOrderResponseDTO update(Long id, PurchaseOrderCreateDTO dto) {
        PurchaseOrder purchaseOrder = findActiveOrThrow(id);

        // Una orden recibida ya movió stock y es historia; una cancelada está cerrada.
        // Solo se edita lo que todavía se está esperando.
        if (purchaseOrder.getStatus() != PurchaseOrder.Status.PENDIENTE) {
            throw new IllegalArgumentException("Solo se puede editar una orden de compra pendiente");
        }
        rechazarProductosRepetidos(dto.getLines(), PurchaseOrderLineCreateDTO::getIdProduct);

        if (!proveedorRepository.existsByIdProveedorAndFechaBajaIsNull(dto.getIdSupplier())) {
            throw new NotFoundException("Proveedor no encontrado");
        }
        for (PurchaseOrderLineCreateDTO line : dto.getLines()) {
            if (!productRepository.existsByIdProductoAndFechaBajaIsNull(line.getIdProduct())) {
                throw new NotFoundException("Producto no encontrado: " + line.getIdProduct());
            }
            // Solo se le compra a un proveedor lo que vende (principal o adicional).
            if (!productRepository.isSoldBySupplier(line.getIdProduct(), dto.getIdSupplier())) {
                throw new ProductoSinProveedorException(line.getIdProduct(), dto.getIdSupplier());
            }
        }

        purchaseOrder.setIdSupplier(dto.getIdSupplier());
        purchaseOrderRepository.save(purchaseOrder);

        // La orden pendiente solo movió cantidad pendiente: se saca la de las líneas viejas
        // y se suma la de las nuevas.
        List<PurchaseOrderLine> oldLines = purchaseOrderLineRepository.findByIdPurchaseOrder(id);
        for (PurchaseOrderLine oldLine : porProducto(oldLines, PurchaseOrderLine::getIdProduct)) {
            productService.revertirStock(oldLine.getIdProduct(), 0, -oldLine.getAmount());
        }
        purchaseOrderLineRepository.deleteAll(oldLines);
        // Ejecuta los DELETE ya: si no, Hibernate manda los INSERT primero y una línea que
        // se conserva (mismo producto) chocaría con la vieja por la clave primaria.
        purchaseOrderLineRepository.flush();

        purchaseOrderLineRepository.saveAll(nuevasLineas(id, dto.getLines()));
        for (PurchaseOrderLineCreateDTO line : porProducto(dto.getLines(), PurchaseOrderLineCreateDTO::getIdProduct)) {
            productService.ajustarStock(line.getIdProduct(), 0, line.getAmount());
        }

        return buildResponse(purchaseOrder);
    }

    @Transactional
    public void deleteById(Long id) {
        PurchaseOrder purchaseOrder = findActiveOrThrow(id);

        List<PurchaseOrderLine> lines = purchaseOrderLineRepository.findByIdPurchaseOrder(id);
        if (purchaseOrder.getStatus() == PurchaseOrder.Status.RECIBIDA) {
            // Lo recibido ya está en disponible: se descuenta de ahí.
            for (PurchaseOrderLine line : porProducto(lines, PurchaseOrderLine::getIdProduct)) {
                productService.revertirStock(line.getIdProduct(), -line.getAmount(), 0);
            }
        } else if (purchaseOrder.getStatus() == PurchaseOrder.Status.PENDIENTE) {
            // Ya no se espera: se libera la cantidad pendiente.
            for (PurchaseOrderLine line : porProducto(lines, PurchaseOrderLine::getIdProduct)) {
                productService.revertirStock(line.getIdProduct(), 0, -line.getAmount());
            }
        }

        purchaseOrder.setDeletedDateTime(LocalDateTime.now());
        purchaseOrder.setIdDeletedByUser(currentUserProvider.requireCurrentUserId());
        purchaseOrderRepository.save(purchaseOrder);
    }

    private static List<PurchaseOrderLine> nuevasLineas(Long idPurchaseOrder, List<PurchaseOrderLineCreateDTO> lineas) {
        return lineas.stream().map(line -> {
            PurchaseOrderLine orderLine = new PurchaseOrderLine();
            orderLine.setIdPurchaseOrder(idPurchaseOrder);
            orderLine.setIdProduct(line.getIdProduct());
            orderLine.setAmount(line.getAmount());
            return orderLine;
        }).toList();
    }

    // La PK de las líneas es (orden, producto): un producto repetido haría fallar el INSERT
    // con un error de base de datos (500). Se rechaza antes con un mensaje claro.
    private static <T> void rechazarProductosRepetidos(List<T> lineas, Function<T, Long> idProducto) {
        Set<Long> vistos = new HashSet<>();
        for (T linea : lineas) {
            Long id = idProducto.apply(linea);
            if (!vistos.add(id)) {
                throw new IllegalArgumentException(
                        "El producto " + id + " está repetido en la orden; unificá las cantidades en una sola línea");
            }
        }
    }

    // Los ajustes de stock se aplican siempre en orden de idProducto: si dos órdenes tocan los
    // mismos productos, bloquean las filas en el mismo orden y no se produce un deadlock.
    private static <T> List<T> porProducto(List<T> lineas, Function<T, Long> idProducto) {
        return lineas.stream().sorted(Comparator.comparing(idProducto)).toList();
    }

    private PurchaseOrder findActiveOrThrow(Long id) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Orden de compra no encontrada"));
        if (purchaseOrder.getDeletedDateTime() != null) {
            throw new NotFoundException("Orden de compra no encontrada");
        }
        return purchaseOrder;
    }

    private PurchaseOrderResponseDTO buildResponse(PurchaseOrder purchaseOrder) {
        List<PurchaseOrderLine> lines = purchaseOrderLineRepository.findByIdPurchaseOrder(purchaseOrder.getIdPurchaseOrder());
        List<PurchaseOrderLineResponseDTO> orderLines = lines.stream()
                .map(l -> new PurchaseOrderLineResponseDTO(l.getIdProduct(), l.getAmount()))
                .collect(Collectors.toList());
        return new PurchaseOrderResponseDTO(
                purchaseOrder.getIdPurchaseOrder(),
                purchaseOrder.getDateTime(),
                purchaseOrder.getIdSupplier(),
                purchaseOrder.getStatus().name(),
                purchaseOrder.getReceivedDateTime(),
                orderLines);
    }

    private PurchaseOrderResponseDTO buildSummary(PurchaseOrder purchaseOrder) {
        return new PurchaseOrderResponseDTO(
                purchaseOrder.getIdPurchaseOrder(),
                purchaseOrder.getDateTime(),
                purchaseOrder.getIdSupplier(),
                purchaseOrder.getStatus().name(),
                purchaseOrder.getReceivedDateTime(),
                null);
    }
}
