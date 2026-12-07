package big_three.wms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

// El operario sale de la sesión (CurrentUserProvider), no del body. ignoreUnknown deja que
// un frontend viejo que todavía manda "idUsuario" siga funcionando: el campo se ignora.
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PickOrderCreateDTO {

    @Valid
    @NotNull(message = "La orden debe tener al menos una línea")
    @Size(min = 1, message = "La orden debe tener al menos una línea")
    private List<PickOrderLineCreateDTO> lineasRetiro;
}
