package big_three.wms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Min;
import lombok.Data;

// cantidadPendiente no se edita a mano: la calculan las órdenes de compra (ver
// docs/correcciones/11-pendiente-no-editable.md). Si un frontend viejo la manda, se ignora.
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StockUpdateDTO {
    @Min(value = 0, message = "La cantidad disponible no puede ser negativa")
    private Integer cantidadDisponible;
}
