package big_three.wms.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Una reactivación de ubicación: la baja que se deshizo y quién/cuándo la deshizo.
 * Ver docs/correcciones/18-reactivar-productos-proveedores-ubicaciones.md
 */
@Entity
@Table(name = "ubicacion_reactivacion")
@Data
@NoArgsConstructor
public class UbicacionReactivacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reactivacion")
    private Long idReactivacion;

    @Column(name = "id_ubicacion", nullable = false)
    private Long idUbicacion;

    @Column(name = "fecha_baja_anterior", nullable = false)
    private LocalDateTime fechaBajaAnterior;

    @Column(name = "id_usuario_baja_anterior")
    private Long idUsuarioBajaAnterior;

    @Column(name = "fecha_reactivacion", nullable = false)
    private LocalDateTime fechaReactivacion;

    @Column(name = "id_usuario_reactivacion", nullable = false)
    private Long idUsuarioReactivacion;
}
