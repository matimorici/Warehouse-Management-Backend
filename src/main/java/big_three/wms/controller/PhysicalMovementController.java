package big_three.wms.controller;

import big_three.wms.dto.PhysicalMovementCreateDTO;
import big_three.wms.dto.PageResponseDTO;
import big_three.wms.dto.PhysicalMovementResponseDTO;
import big_three.wms.service.PhysicalMovementService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/movimientos-fisicos")

public class PhysicalMovementController {
    private final PhysicalMovementService movementService;

    public PhysicalMovementController(PhysicalMovementService movementService) {
        this.movementService = movementService;
    }

    @PostMapping
    public ResponseEntity<PhysicalMovementResponseDTO> create(@Valid @RequestBody PhysicalMovementCreateDTO createDTO) {
        PhysicalMovementResponseDTO response = movementService.create(createDTO);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Lista paginada, del movimiento más reciente al más viejo. Filtros opcionales (se aplica
     * el primero que venga): idProduct, idUser, o from+to. page empieza en 0; size default 50,
     * máximo 200.
     */
    @GetMapping
    public ResponseEntity<PageResponseDTO<PhysicalMovementResponseDTO>> list(
            @RequestParam(required = false) Long idProduct,
            @RequestParam(required = false) Long idUser,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + PhysicalMovementService.TAMANIO_POR_DEFECTO) int size) {
        if (idProduct != null) {
            return ResponseEntity.ok(movementService.findByIdProduct(idProduct, page, size));
        }
        if (idUser != null) {
            return ResponseEntity.ok(movementService.findByIdUser(idUser, page, size));
        }
        if (from != null || to != null) {
            return ResponseEntity.ok(movementService.findByDateTimeRange(from, to, page, size));
        }
        return ResponseEntity.ok(movementService.findAll(page, size));
    }
}
