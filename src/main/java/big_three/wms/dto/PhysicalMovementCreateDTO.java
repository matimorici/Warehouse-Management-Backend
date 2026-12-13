package big_three.wms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

// El usuario sale de la sesión (CurrentUserProvider), no del body. ignoreUnknown deja que
// un frontend viejo que todavía manda "idUser" siga funcionando: el campo se ignora.
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PhysicalMovementCreateDTO {
    @NotNull(message = "Se requiere ID de producto")
    private Long idProduct;

    private Long idLocationFrom;

    @NotNull(message = "Lugar de Destino es requerido")
    private Long idLocationTo;
}