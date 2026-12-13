package big_three.wms.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.io.Serializable;

@Entity
@Table(name = "linea_compra")
@IdClass(PurchaseOrderLine.PurchaseOrderLineId.class)
@Data
@NoArgsConstructor
public class PurchaseOrderLine implements Persistable<PurchaseOrderLine.PurchaseOrderLineId> {
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PurchaseOrderLineId implements Serializable {
        private Long idPurchaseOrder;
        private Long idProduct;
    }

    @Id
    @Column(name = "id_orden_compra", nullable = false)
    private Long idPurchaseOrder;

    @Id
    @Column(name = "id_producto", nullable = false)
    private Long idProduct;

    @Column(name = "cantidad", nullable = false)
    private Integer amount;

    // Persistable: la clave es compuesta y la asignamos nosotros, así que Spring Data no
    // puede saber si la fila es nueva. Sin esto, cada save() hace un SELECT (merge) antes
    // del INSERT. Con isNew() = true en las líneas recién creadas usa persist directo y
    // Hibernate puede mandar todos los INSERT en lote. Ver docs/correcciones/08-guardado-en-lote.md
    @Transient
    private transient boolean nuevo = true;

    @Override
    public PurchaseOrderLineId getId() {
        return new PurchaseOrderLineId(idPurchaseOrder, idProduct);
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
