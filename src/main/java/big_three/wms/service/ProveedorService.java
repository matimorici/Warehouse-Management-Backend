package big_three.wms.service;

import big_three.wms.exception.DadoDeBajaException;
import big_three.wms.repository.ProveedorReactivacionRepository;
import big_three.wms.model.ProveedorReactivacion;
import big_three.wms.exception.NotFoundException;
import big_three.wms.model.Proveedor;
import big_three.wms.model.PurchaseOrder;
import big_three.wms.dto.ProveedorCreateDTO;
import big_three.wms.dto.ProveedorResponseDTO;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.ProveedorRepository;
import big_three.wms.repository.PurchaseOrderRepository;
import big_three.wms.security.CurrentUserProvider;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProveedorService {

    private final ProveedorRepository proveedorRepository;
    private final ProductRepository productRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final ProveedorReactivacionRepository proveedorReactivacionRepository;
    private final CurrentUserProvider currentUserProvider;

    public ProveedorService(ProveedorRepository proveedorRepository,
                            ProductRepository productRepository,
                            PurchaseOrderRepository purchaseOrderRepository,
                            ProveedorReactivacionRepository proveedorReactivacionRepository,
                            CurrentUserProvider currentUserProvider) {
        this.proveedorRepository = proveedorRepository;
        this.productRepository = productRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.proveedorReactivacionRepository = proveedorReactivacionRepository;
        this.currentUserProvider = currentUserProvider;
    }

    public ProveedorResponseDTO create(ProveedorCreateDTO dto) {
        proveedorRepository.findByCuit(dto.getCuit()).ifPresent(existente -> {
            // Dado de baja: ofrecer reactivarlo (409 con el id) en vez de crear otro.
            if (existente.getFechaBaja() != null) {
                throw DadoDeBajaException.proveedor(existente.getIdProveedor(), dto.getCuit());
            }
            throw new IllegalArgumentException("Ya existe un proveedor con ese CUIT: " + dto.getCuit());
        });
        Proveedor p = new Proveedor();
        p.setCuit(dto.getCuit());
        p.setRazonSocial(dto.getRazonSocial());
        p.setTelefono(dto.getTelefono());
        p.setMail(dto.getMail());
        p.setDireccion(dto.getDireccion());
        Proveedor saved = proveedorRepository.save(p);
        return convertToResponseDTO(saved);
    }

    public List<ProveedorResponseDTO> findAll() {
        return proveedorRepository.findByFechaBajaIsNull()
                .stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public ProveedorResponseDTO findById(Long id) {
        Proveedor p = proveedorRepository.findByIdProveedorAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado"));
        return convertToResponseDTO(p);
    }

    public ProveedorResponseDTO update(Long id, ProveedorCreateDTO dto) {
        Proveedor p = proveedorRepository.findByIdProveedorAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado"));
        if (!p.getCuit().equals(dto.getCuit()) && proveedorRepository.existsByCuit(dto.getCuit())) {
            throw new IllegalArgumentException(
                    "Ya existe un proveedor con ese CUIT (puede estar dado de baja): " + dto.getCuit());
        }
        p.setCuit(dto.getCuit());
        p.setRazonSocial(dto.getRazonSocial());
        p.setTelefono(dto.getTelefono());
        p.setMail(dto.getMail());
        p.setDireccion(dto.getDireccion());
        Proveedor updated = proveedorRepository.save(p);
        return convertToResponseDTO(updated);
    }

    @Transactional
    public void deleteById(Long id) {
        Proveedor p = proveedorRepository.findByIdProveedorAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado para eliminar"));

        boolean hasActiveProducts = productRepository.existsByProveedor_IdProveedorAndFechaBajaIsNull(id);
        boolean hasPendingPurchaseOrders = purchaseOrderRepository
                .existsByIdSupplierAndStatusAndDeletedDateTimeIsNull(id, PurchaseOrder.Status.PENDIENTE);
        if (hasActiveProducts || hasPendingPurchaseOrders) {
            throw new IllegalArgumentException(
                    "No se puede dar de baja un proveedor con productos activos u órdenes pendientes");
        }

        p.setFechaBaja(LocalDateTime.now());
        p.setIdUsuarioBaja(currentUserProvider.requireCurrentUserId());
        proveedorRepository.save(p);
    }

    /**
     * Vuelve a activar un proveedor dado de baja. Guarda antes la baja que se deshace en
     * proveedor_reactivacion. Sus productos dados de baja no se reactivan solos.
     */
    @Transactional
    public ProveedorResponseDTO reactivar(Long id) {
        Proveedor p = proveedorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado"));
        if (p.getFechaBaja() == null) {
            throw new IllegalArgumentException("El proveedor ya está activo");
        }

        ProveedorReactivacion registro = new ProveedorReactivacion();
        registro.setIdProveedor(id);
        registro.setFechaBajaAnterior(p.getFechaBaja());
        registro.setIdUsuarioBajaAnterior(p.getIdUsuarioBaja());
        registro.setFechaReactivacion(LocalDateTime.now());
        registro.setIdUsuarioReactivacion(currentUserProvider.requireCurrentUserId());
        proveedorReactivacionRepository.save(registro);

        p.setFechaBaja(null);
        p.setIdUsuarioBaja(null);
        return convertToResponseDTO(proveedorRepository.save(p));
    }

    private ProveedorResponseDTO convertToResponseDTO(Proveedor proveedor) {
        ProveedorResponseDTO response = new ProveedorResponseDTO();
        response.setIdProveedor(proveedor.getIdProveedor());
        response.setCuit(proveedor.getCuit());
        response.setRazonSocial(proveedor.getRazonSocial());
        response.setTelefono(proveedor.getTelefono());
        response.setMail(proveedor.getMail());
        response.setDireccion(proveedor.getDireccion());
        return response;
    }
}
