package big_three.wms.controller;

import big_three.wms.dto.ProductoProveedorResponseDTO;
import big_three.wms.service.ProductoProveedorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Proveedores de un producto (principal + adicionales). Mismos permisos que /api/productos/**. */
@RestController
@RequestMapping("/api/productos/{idProducto}/proveedores")
public class ProductoProveedorController {

    private final ProductoProveedorService productoProveedorService;

    public ProductoProveedorController(ProductoProveedorService productoProveedorService) {
        this.productoProveedorService = productoProveedorService;
    }

    @GetMapping
    public ResponseEntity<List<ProductoProveedorResponseDTO>> list(@PathVariable Long idProducto) {
        return ResponseEntity.ok(productoProveedorService.findByProducto(idProducto));
    }

    @PostMapping("/{idProveedor}")
    public ResponseEntity<List<ProductoProveedorResponseDTO>> add(@PathVariable Long idProducto,
                                                                  @PathVariable Long idProveedor) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productoProveedorService.agregar(idProducto, idProveedor));
    }

    @DeleteMapping("/{idProveedor}")
    public ResponseEntity<Void> remove(@PathVariable Long idProducto, @PathVariable Long idProveedor) {
        productoProveedorService.quitar(idProducto, idProveedor);
        return ResponseEntity.noContent().build();
    }
}
