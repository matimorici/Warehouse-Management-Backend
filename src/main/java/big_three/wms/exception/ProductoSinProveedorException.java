package big_three.wms.exception;

import lombok.Getter;

/**
 * Una orden de compra incluye un producto que el proveedor de la orden no vende. Responde
 * 409 con los ids involucrados para que el frontend pueda ofrecer asociarlos con
 * {@code POST /api/productos/{idProducto}/proveedores/{idProveedor}}.
 */
@Getter
public class ProductoSinProveedorException extends ConflictException {

    public static final String CODIGO = "PRODUCTO_SIN_PROVEEDOR";

    private final Long idProducto;
    private final Long idProveedor;

    public ProductoSinProveedorException(Long idProducto, Long idProveedor) {
        super("El producto " + idProducto + " no está asociado al proveedor " + idProveedor
                + ". Se puede agregar como proveedor del producto.");
        this.idProducto = idProducto;
        this.idProveedor = idProveedor;
    }
}
