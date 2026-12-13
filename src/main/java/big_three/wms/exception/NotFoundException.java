package big_three.wms.exception;

/**
 * El recurso pedido (o uno referenciado en el pedido) no existe o está dado de baja.
 * {@link GlobalExceptionHandler} la traduce a 404. Extiende {@link RuntimeException} para
 * que el código y los tests que esperaban RuntimeException sigan funcionando.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
