package big_three.wms.exception;

/**
 * El pedido es válido pero choca con el estado actual de los datos (por ejemplo, no
 * alcanza el stock o la orden ya está cancelada). {@link GlobalExceptionHandler} la
 * traduce a 409. Extiende {@link RuntimeException} para no romper a quien la capture así.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
