package big_three.wms.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Una reactivación de usuario: la baja que se deshizo y quién/cuándo la deshizo.
 * Ver docs/correcciones/17-reactivar-usuarios.md
 */
@Entity
@Table(name = "usuario_reactivacion")
@Data
@NoArgsConstructor
public class UsuarioReactivacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reactivacion")
    private Long idReactivacion;

    @Column(name = "id_usuario", nullable = false)
    private Long idUsuario;

    @Column(name = "fecha_baja_anterior", nullable = false)
    private LocalDateTime fechaBajaAnterior;

    @Column(name = "id_usuario_baja_anterior")
    private Long idUsuarioBajaAnterior;

    @Column(name = "fecha_reactivacion", nullable = false)
    private LocalDateTime fechaReactivacion;

    @Column(name = "id_usuario_reactivacion", nullable = false)
    private Long idUsuarioReactivacion;
}
