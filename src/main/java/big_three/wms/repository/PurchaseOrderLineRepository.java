package big_three.wms.repository;

import big_three.wms.model.PurchaseOrder;
import big_three.wms.model.PurchaseOrderLine;
import big_three.wms.model.PurchaseOrderLine.PurchaseOrderLineId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PurchaseOrderLineRepository extends JpaRepository<PurchaseOrderLine, PurchaseOrderLineId> {

    List<PurchaseOrderLine> findByIdPurchaseOrder(Long idPurchaseOrder);

    /**
     * Indica si el producto figura en alguna orden de compra activa (sin baja) con el estado
     * dado. Se usa para no dar de baja un producto que todavía se espera recibir.
     */
    @Query("""
            SELECT COUNT(l) > 0
            FROM PurchaseOrderLine l, PurchaseOrder o
            WHERE o.idPurchaseOrder = l.idPurchaseOrder
              AND l.idProduct = :idProducto
              AND o.status = :estado
              AND o.deletedDateTime IS NULL
            """)
    boolean existsProductInActiveOrderWithStatus(@Param("idProducto") Long idProducto,
                                                 @Param("estado") PurchaseOrder.Status estado);

    /** Igual que el anterior, pero solo para órdenes de un proveedor. */
    @Query("""
            SELECT COUNT(l) > 0
            FROM PurchaseOrderLine l, PurchaseOrder o
            WHERE o.idPurchaseOrder = l.idPurchaseOrder
              AND l.idProduct = :idProducto
              AND o.idSupplier = :idProveedor
              AND o.status = :estado
              AND o.deletedDateTime IS NULL
            """)
    boolean existsProductInActiveOrderOfSupplierWithStatus(@Param("idProducto") Long idProducto,
                                                           @Param("idProveedor") Long idProveedor,
                                                           @Param("estado") PurchaseOrder.Status estado);
}
