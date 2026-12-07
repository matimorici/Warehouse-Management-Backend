package big_three.wms.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String ERROR_INTERNO = "Error interno del servidor";

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleMethodArgumentTypeMismatch(
            MethodArgumentTypeMismatchException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "El parámetro '" + e.getName() + "' tiene un valor inválido"));
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }

    // Una restricción de la base (UNIQUE, FK, CHECK) rechazó la operación. El mensaje
    // original trae SQL y nombres de tablas: se loguea, pero al cliente va uno genérico.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("Violación de integridad de datos", e);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "La operación entra en conflicto con datos existentes"));
    }

    // Además del mensaje, manda los ids y un código para que el frontend pueda ofrecer
    // "Agregar proveedor al producto" (POST /api/productos/{idProducto}/proveedores/{idProveedor}).
    @ExceptionHandler(ProductoSinProveedorException.class)
    public ResponseEntity<Map<String, Object>> handleProductoSinProveedor(ProductoSinProveedorException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", e.getMessage(),
                "codigo", ProductoSinProveedorException.CODIGO,
                "idProducto", e.getIdProducto(),
                "idProveedor", e.getIdProveedor()));
    }

    // Alta con el dato único (CUIL, CUIT, código de barras) de un registro dado de baja: el
    // frontend puede ofrecer reactivarlo (POST .../{id}/reactivar). Cubre usuarios, productos
    // y proveedores; el nombre del campo del id depende de la entidad.
    @ExceptionHandler(DadoDeBajaException.class)
    public ResponseEntity<Map<String, Object>> handleDadoDeBaja(DadoDeBajaException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", e.getMessage(),
                "codigo", e.getCodigo(),
                e.getCampoId(), e.getId()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict(ConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }

    // Último recurso: algo que no es un error de negocio (los de negocio usan
    // IllegalArgumentException, NotFoundException o ConflictException). El detalle puede
    // traer información interna, así que va al log y el cliente recibe un mensaje genérico.
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntime(RuntimeException e) {
        log.error("Error no controlado", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", ERROR_INTERNO));
    }

    @ExceptionHandler(TooManyAttemptsException.class)
    public ResponseEntity<Map<String, String>> handleTooManyAttempts(TooManyAttemptsException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", e.getMessage()));
    }

}
