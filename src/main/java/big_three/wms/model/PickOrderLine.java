package big_three.wms.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.io.Serializable;

@Entity
@Table(name = "linea_retiro")
@IdClass(PickOrderLine.PickOrderLineId.class)
@Data
@NoArgsConstructor
public class PickOrderLine implements Persistable<PickOrderLine.PickOrderLineId> {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PickOrderLineId implements Serializable {
        private Long idOrdenRetiro;
        private Long idProducto;
    }

    @Id
    @Column(name = "id_orden_retiro", nullable = false)
    private Long idOrdenRetiro;

    @Id
    @Column(name = "id_producto", nullable = false)
    private Long idProducto;

    @Column(nullable = false)
    private Integer cantidad;

    // Persistable: la clave es compuesta y la asignamos nosotros, así que Spring Data no
    // puede saber si la fila es nueva. Sin esto, cada save() hace un SELECT (merge) antes
    // del INSERT. Con isNew() = true en las líneas recién creadas usa persist directo y
    // Hibernate puede mandar todos los INSERT en lote. Ver docs/correcciones/08-guardado-en-lote.md
    @Transient
    private transient boolean nuevo = true;

    @Override
    public PickOrderLineId getId() {
        return new PickOrderLineId(idOrdenRetiro, idProducto);
    }

    @Override
    public boolean isNew() {
        return nuevo;
    }

    @PostLoad
    @PostPersist
    void marcarPersistido() {
        this.nuevo = false;
    }
}
