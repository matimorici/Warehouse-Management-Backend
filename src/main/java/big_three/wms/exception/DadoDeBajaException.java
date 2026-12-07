package big_three.wms.exception;

import lombok.Getter;

/**
 * Se intentó dar de alta algo cuyo dato único (CUIL, CUIT, código de barras) pertenece a un
 * registro dado de baja. Responde 409 con un código y el id del registro, para que el frontend
 * ofrezca reactivarlo ({@code POST .../{id}/reactivar}) en lugar de crear uno nuevo.
 * Ver docs/correcciones/18-reactivar-productos-proveedores-ubicaciones.md
 */
@Getter
public class DadoDeBajaException extends ConflictException {

    private final String codigo;
    /** Nombre del campo con el id en la respuesta (idUsuario, idProducto, idProveedor). */
    private final String campoId;
    private final Long id;

    public DadoDeBajaException(String codigo, String campoId, Long id, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
        this.campoId = campoId;
        this.id = id;
    }

    public static DadoDeBajaException producto(Long idProducto, String codigoBarras) {
        return new DadoDeBajaException("PRODUCTO_DADO_DE_BAJA", "idProducto", idProducto,
                "Ya existe un producto dado de baja con el código de barras " + codigoBarras + ". Se puede reactivar.");
    }

    public static DadoDeBajaException proveedor(Long idProveedor, String cuit) {
        return new DadoDeBajaException("PROVEEDOR_DADO_DE_BAJA", "idProveedor", idProveedor,
                "Ya existe un proveedor dado de baja con el CUIT " + cuit + ". Se puede reactivar.");
    }
}
