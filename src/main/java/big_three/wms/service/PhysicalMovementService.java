package big_three.wms.service;

import big_three.wms.exception.NotFoundException;
import big_three.wms.dto.PhysicalMovementCreateDTO;
import big_three.wms.dto.PageResponseDTO;
import big_three.wms.dto.PhysicalMovementResponseDTO;
import big_three.wms.model.PhysicalMovement;
import big_three.wms.repository.LocationRepository;
import big_three.wms.repository.PhysicalMovementRepository;
import big_three.wms.repository.ProductRepository;
import big_three.wms.repository.UserRepository;
import big_three.wms.security.CurrentUserProvider;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;

@Service
public class PhysicalMovementService {
    // Append-only service: only records movement events; it never updates or deletes them,
    // and it does not touch Stock.
    private final PhysicalMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final LocationRepository locationRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;

    public PhysicalMovementService(PhysicalMovementRepository movementRepository,
                                   ProductRepository productRepository,
                                   LocationRepository locationRepository,
                                   UserRepository userRepository,
                                   CurrentUserProvider currentUserProvider) {
        this.movementRepository = movementRepository;
        this.productRepository = productRepository;
        this.locationRepository = locationRepository;
        this.userRepository = userRepository;
        this.currentUserProvider = currentUserProvider;
    }

    @Transactional
    public PhysicalMovementResponseDTO create(PhysicalMovementCreateDTO dto) {
        productRepository.findByIdProductoAndFechaBajaIsNull(dto.getIdProduct())
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));
        if (dto.getIdLocationFrom() != null) {
            Long idLocationFrom = dto.getIdLocationFrom();
            locationRepository.findByIdAndDeletedDateTimeIsNull(idLocationFrom)
                    .orElseThrow(() -> new NotFoundException("Ubicación de origen no encontrada"));
        }
        locationRepository.findByIdAndDeletedDateTimeIsNull(dto.getIdLocationTo())
                .orElseThrow(() -> new NotFoundException("Ubicación de destino no encontrada"));
        // Quien registra el movimiento es el usuario de la sesión, nunca un id del body.
        Long idUser = currentUserProvider.requireCurrentUserId();
        userRepository.findByIdUsuarioAndFechaBajaIsNull(idUser)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        PhysicalMovement movement = new PhysicalMovement();
        movement.setIdProduct(dto.getIdProduct());
        movement.setDateTime(LocalDateTime.now());
        movement.setIdLocationFrom(dto.getIdLocationFrom());
        movement.setIdLocationTo(dto.getIdLocationTo());
        movement.setIdUser(idUser);

        PhysicalMovement saved = movementRepository.save(movement);
        return convertToResponseDTO(saved);
    }

    private PhysicalMovementResponseDTO convertToResponseDTO(PhysicalMovement movement) {
        PhysicalMovementResponseDTO responseDTO = new PhysicalMovementResponseDTO();
        responseDTO.setIdProduct(movement.getIdProduct());
        responseDTO.setDateTime(movement.getDateTime());
        responseDTO.setIdLocationFrom(movement.getIdLocationFrom());
        responseDTO.setIdLocationTo(movement.getIdLocationTo());
        responseDTO.setIdUser(movement.getIdUser());
        return responseDTO;
    }

    // Listados paginados (el historial de movimientos solo crece). Ver
    // docs/correcciones/14-paginacion-movimientos.md
    public static final int TAMANIO_POR_DEFECTO = 50;
    public static final int TAMANIO_MAXIMO = 200;

    public PageResponseDTO<PhysicalMovementResponseDTO> findAll(int page, int size) {
        return PageResponseDTO.of(movementRepository.findPage(pagina(page, size)), this::convertToResponseDTO);
    }

    public PageResponseDTO<PhysicalMovementResponseDTO> findByIdProduct(Long idProduct, int page, int size) {
        return PageResponseDTO.of(movementRepository.findPageByIdProduct(idProduct, pagina(page, size)),
                this::convertToResponseDTO);
    }

    public PageResponseDTO<PhysicalMovementResponseDTO> findByIdUser(Long idUser, int page, int size) {
        return PageResponseDTO.of(movementRepository.findPageByIdUser(idUser, pagina(page, size)),
                this::convertToResponseDTO);
    }

    public PageResponseDTO<PhysicalMovementResponseDTO> findByDateTimeRange(LocalDateTime from, LocalDateTime to,
                                                                           int page, int size) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Se requieren tanto fecha de inicio como de fin");
        }
        return PageResponseDTO.of(movementRepository.findPageByDateTimeRange(from, to, pagina(page, size)),
                this::convertToResponseDTO);
    }

    private static Pageable pagina(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("La página no puede ser negativa");
        }
        if (size < 1 || size > TAMANIO_MAXIMO) {
            throw new IllegalArgumentException("El tamaño de página debe estar entre 1 y " + TAMANIO_MAXIMO);
        }
        // Sin Sort: el orden lo fija cada query (más reciente primero).
        return PageRequest.of(page, size);
    }
}
