package big_three.wms.controller;

import big_three.wms.dto.ProductCreateDTO;
import big_three.wms.dto.ProductResponseDTO;
import big_three.wms.dto.StockResponseDTO;
import big_three.wms.dto.StockUpdateDTO;
import big_three.wms.service.BarcodeService;
import big_three.wms.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/productos")

public class ProductController {

    private final ProductService productService;
    private final BarcodeService barcodeService;

    public ProductController(ProductService productService, BarcodeService barcodeService) {
        this.productService = productService;
        this.barcodeService = barcodeService;
    }

    @PostMapping
    public ResponseEntity<ProductResponseDTO> create(@Valid @RequestBody ProductCreateDTO dto) {
        ProductResponseDTO response = productService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<ProductResponseDTO>> list() {
        return ResponseEntity.ok(productService.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponseDTO> search(@PathVariable Long id) {
        return ResponseEntity.ok(productService.findById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductResponseDTO> update(@PathVariable Long id,
            @Valid @RequestBody ProductCreateDTO dto) {
        return ResponseEntity.ok(productService.update(id, dto));
    }

    /** Vuelve a activar un producto dado de baja. */
    @PostMapping("/{id}/reactivar")
    public ResponseEntity<ProductResponseDTO> reactivar(@PathVariable Long id) {
        return ResponseEntity.ok(productService.reactivar(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        productService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/barcode")
    public ResponseEntity<byte[]> getBarcode(@PathVariable Long id) {
        byte[] png = barcodeService.getBarcodePng(id);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"barcode-" + id + ".png\"")
                .body(png);
    }

    @GetMapping("/{id}/stock")
    public ResponseEntity<StockResponseDTO> getStock(@PathVariable Long id) {
        return ResponseEntity.ok(productService.findStockByIdProducto(id));
    }

    @PutMapping("/{id}/stock")
    public ResponseEntity<StockResponseDTO> updateStock(@PathVariable Long id,
            @Valid @RequestBody StockUpdateDTO dto) {
        return ResponseEntity.ok(productService.updateStock(id, dto));
    }
}