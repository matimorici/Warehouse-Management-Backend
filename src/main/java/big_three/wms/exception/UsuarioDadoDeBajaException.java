package big_three.wms.exception;

/**
 * Se intentó dar de alta un usuario con el CUIL de uno dado de baja. Responde 409 con el id
 * para que el frontend ofrezca reactivarlo con {@code POST /api/usuarios/{id}/reactivar}.
 */
public class UsuarioDadoDeBajaException extends DadoDeBajaException {

    public static final String CODIGO = "USUARIO_DADO_DE_BAJA";

    public UsuarioDadoDeBajaException(Long idUsuario, String cuil) {
        super(CODIGO, "idUsuario", idUsuario,
                "Ya existe un usuario dado de baja con el CUIL " + cuil + ". Se puede reactivar.");
    }

    public Long getIdUsuario() {
        return getId();
    }
}
