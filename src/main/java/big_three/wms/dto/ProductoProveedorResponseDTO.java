package big_three.wms.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Un proveedor al que se le puede comprar el producto. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductoProveedorResponseDTO {
    private Long idProveedor;
    private String razonSocial;
    /** true para el proveedor principal (producto.id_proveedor), false para los adicionales. */
    private boolean principal;
}
