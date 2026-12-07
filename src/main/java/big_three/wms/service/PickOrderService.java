package big_three.wms.service;

import big_three.wms.exception.NotFoundException;
import big_three.wms.dto.PickOrderCreateDTO;
import big_three.wms.dto.PickOrderLineCreateDTO;
import big_three.wms.dto.PickOrderLineResponseDTO;
import big_three.wms.dto.PickOrderResponseDTO;
import big_three.wms.model.PickOrder;
import big_three.wms.model.PickOrderLine;
import big_three.wms.repository.PickOrderLineRepository;
import big_three.wms.repository.PickOrderRepository;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.UserRepository;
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
public class PickOrderService {

    private final PickOrderRepository pickOrderRepository;
    private final PickOrderLineRepository pickOrderLineRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final CurrentUserProvider currentUserProvider;

    public PickOrderService(PickOrderRepository pickOrderRepository,
            PickOrderLineRepository pickOrderLineRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            ProductService productService,
            CurrentUserProvider currentUserProvider) {
        this.pickOrderRepository = pickOrderRepository;
        this.pickOrderLineRepository = pickOrderLineRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public PickOrderResponseDTO create(PickOrderCreateDTO dto) {
        rechazarProductosRepetidos(dto.getLineasRetiro(), PickOrderLineCreateDTO::getIdProducto);
        // El operario de la orden es siempre el usuario de la sesión, nunca un id del body.
        Long idUsuario = currentUserProvider.requireCurrentUserId();
        if (!userRepository.existsByIdUsuarioAndFechaBajaIsNull(idUsuario)) {
            throw new NotFoundException("Usuario no encontrado");
        }
        for (PickOrderLineCreateDTO lineaRetiro : dto.getLineasRetiro()) {
            if (!productRepository.existsByIdProductoAndFechaBajaIsNull(lineaRetiro.getIdProducto())) {
                throw new NotFoundException("Producto no encontrado: " + lineaRetiro.getIdProducto());
            }
        }

        PickOrder order = new PickOrder();
        order.setIdUsuario(idUsuario);
        order.setFechaHora(LocalDateTime.now());
        PickOrder savedOrder = pickOrderRepository.save(order);

        pickOrderLineRepository.saveAll(nuevasLineas(savedOrder.getIdOrdenRetiro(), dto.getLineasRetiro()));

        for (PickOrderLineCreateDTO lineaRetiro : porProducto(dto.getLineasRetiro(), PickOrderLineCreateDTO::getIdProducto)) {
            // Un retiro solo descuenta disponible: no hay un paso posterior de "completar".
            productService.ajustarStock(lineaRetiro.getIdProducto(), -lineaRetiro.getCantidad(), 0);
        }

        return buildResponse(savedOrder);
    }

    public List<PickOrderResponseDTO> findAllSummaries() {
        return pickOrderRepository.findByFechaBajaIsNull()
                .stream()
                .map(this::buildSummary)
                .collect(Collectors.toList());
    }

    public PickOrderResponseDTO findById(Long id) {
        return buildResponse(findActiveOrThrow(id));
    }

    @Transactional
    public PickOrderResponseDTO update(Long id, PickOrderCreateDTO dto) {
        PickOrder order = findActiveOrThrow(id);
        rechazarProductosRepetidos(dto.getLineasRetiro(), PickOrderLineCreateDTO::getIdProducto);

        // La edición cambia solo las líneas: el operario que hizo el retiro se conserva.
        for (PickOrderLineCreateDTO lineaRetiro : dto.getLineasRetiro()) {
            if (!productRepository.existsByIdProductoAndFechaBajaIsNull(lineaRetiro.getIdProducto())) {
                throw new NotFoundException("Producto no encontrado: " + lineaRetiro.getIdProducto());
            }
        }

        List<PickOrderLine> oldLines = pickOrderLineRepository.findByIdOrdenRetiro(id);
        for (PickOrderLine oldLine : porProducto(oldLines, PickOrderLine::getIdProducto)) {
            productService.revertirStock(oldLine.getIdProducto(), oldLine.getCantidad(), 0);
        }

        pickOrderLineRepository.deleteAll(oldLines);
        // Ejecuta los DELETE ya: si no, Hibernate manda los INSERT primero y una línea que
        // se conserva (mismo producto) chocaría con la vieja por la clave primaria.
        pickOrderLineRepository.flush();

        pickOrderLineRepository.saveAll(nuevasLineas(id, dto.getLineasRetiro()));

        for (PickOrderLineCreateDTO lineaRetiro : porProducto(dto.getLineasRetiro(), PickOrderLineCreateDTO::getIdProducto)) {
            // Un retiro solo descuenta disponible: no hay un paso posterior de "completar".
            productService.ajustarStock(lineaRetiro.getIdProducto(), -lineaRetiro.getCantidad(), 0);
        }

        return buildResponse(order);
    }

    @Transactional
    public void deleteById(Long id) {
        PickOrder order = findActiveOrThrow(id);
        List<PickOrderLine> lines = pickOrderLineRepository.findByIdOrdenRetiro(id);
        for (PickOrderLine line : porProducto(lines, PickOrderLine::getIdProducto)) {
            productService.revertirStock(line.getIdProducto(), line.getCantidad(), 0);
        }
        order.setFechaBaja(LocalDateTime.now());
        order.setIdUsuarioBaja(currentUserProvider.requireCurrentUserId());
        pickOrderRepository.save(order);
    }

    private static List<PickOrderLine> nuevasLineas(Long idOrdenRetiro, List<PickOrderLineCreateDTO> lineas) {
        return lineas.stream().map(lineaRetiro -> {
            PickOrderLine line = new PickOrderLine();
            line.setIdOrdenRetiro(idOrdenRetiro);
            line.setIdProducto(lineaRetiro.getIdProducto());
            line.setCantidad(lineaRetiro.getCantidad());
            return line;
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

    private PickOrder findActiveOrThrow(Long id) {
        PickOrder order = pickOrderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Orden de retiro no encontrada"));
        if (order.getFechaBaja() != null) {
            throw new NotFoundException("Orden de retiro no encontrada");
        }
        return order;
    }

    private PickOrderResponseDTO buildResponse(PickOrder order) {
        List<PickOrderLine> lines = pickOrderLineRepository.findByIdOrdenRetiro(order.getIdOrdenRetiro());
        List<PickOrderLineResponseDTO> lineasRetiro = lines.stream()
                .map(l -> new PickOrderLineResponseDTO(l.getIdProducto(), l.getCantidad()))
                .collect(Collectors.toList());
        return new PickOrderResponseDTO(
                order.getIdOrdenRetiro(),
                order.getFechaHora(),
                order.getIdUsuario(),
                lineasRetiro);
    }

    private PickOrderResponseDTO buildSummary(PickOrder order) {
        return new PickOrderResponseDTO(
                order.getIdOrdenRetiro(),
                order.getFechaHora(),
                order.getIdUsuario(),
                null);
    }
}
