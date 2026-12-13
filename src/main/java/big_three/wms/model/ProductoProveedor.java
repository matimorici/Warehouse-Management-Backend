package big_three.wms.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Proveedor adicional de un producto (además del principal, {@code producto.id_proveedor}).
 * Ver docs/correcciones/13-proveedores-por-producto.md
 */
@Entity
@Table(name = "producto_proveedor")
@IdClass(ProductoProveedor.ProductoProveedorId.class)
@Data
@NoArgsConstructor
public class ProductoProveedor implements Persistable<ProductoProveedor.ProductoProveedorId> {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductoProveedorId implements Serializable {
        private Long idProducto;
        private Long idProveedor;
    }

    @Id
    @Column(name = "id_producto", nullable = false)
    private Long idProducto;

    @Id
    @Column(name = "id_proveedor", nullable = false)
    private Long idProveedor;

    @Column(name = "fecha_alta", nullable = false)
    private LocalDateTime fechaAlta;

    @Column(name = "id_usuario_alta")
    private Long idUsuarioAlta;

    // Misma idea que en las líneas de órdenes: clave compuesta asignada a mano, así que
    // se indica a Spring Data cuándo es nueva para que use persist y no merge.
    @Transient
    private transient boolean nuevo = true;

    @Override
    public ProductoProveedorId getId() {
        return new ProductoProveedorId(idProducto, idProveedor);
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
