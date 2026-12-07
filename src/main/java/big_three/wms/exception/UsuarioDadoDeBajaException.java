package big_three.wms.exception;

import lombok.Getter;

/**
 * Se intentó dar de alta un usuario con el CUIL de uno dado de baja. Responde 409 con el id
 * para que el frontend ofrezca reactivarlo con {@code POST /api/usuarios/{id}/reactivar}.
 */
@Getter
public class UsuarioDadoDeBajaException extends ConflictException {

    public static final String CODIGO = "USUARIO_DADO_DE_BAJA";

    private final Long idUsuario;

    public UsuarioDadoDeBajaException(Long idUsuario, String cuil) {
        super("Ya existe un usuario dado de baja con el CUIL " + cuil + ". Se puede reactivar.");
        this.idUsuario = idUsuario;
    }
}
