package big_three.wms.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Una página de resultados. Se usa en lugar de devolver {@link Page} directamente para que
 * el JSON tenga un formato propio y estable (Spring desaconseja serializar PageImpl).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResponseDTO<T> {
    private List<T> content;
    /** Número de página, empezando en 0. */
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;

    public static <E, T> PageResponseDTO<T> of(Page<E> pagina, Function<E, T> mapper) {
        return new PageResponseDTO<>(
                pagina.getContent().stream().map(mapper).toList(),
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages());
    }
}
