package big_three.wms.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Una reactivación de proveedor: la baja que se deshizo y quién/cuándo la deshizo.
 * Ver docs/correcciones/18-reactivar-productos-proveedores-ubicaciones.md
 */
@Entity
@Table(name = "proveedor_reactivacion")
@Data
@NoArgsConstructor
public class ProveedorReactivacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reactivacion")
    private Long idReactivacion;

    @Column(name = "id_proveedor", nullable = false)
    private Long idProveedor;

    @Column(name = "fecha_baja_anterior", nullable = false)
    private LocalDateTime fechaBajaAnterior;

    @Column(name = "id_usuario_baja_anterior")
    private Long idUsuarioBajaAnterior;

    @Column(name = "fecha_reactivacion", nullable = false)
    private LocalDateTime fechaReactivacion;

    @Column(name = "id_usuario_reactivacion", nullable = false)
    private Long idUsuarioReactivacion;
}
