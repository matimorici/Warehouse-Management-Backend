package big_three.wms.controller;

import big_three.wms.exception.DadoDeBajaException;
import big_three.wms.exception.ConflictException;
import big_three.wms.exception.NotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import big_three.wms.config.SecurityConfig;
import big_three.wms.dto.ProductResponseDTO;
import big_three.wms.dto.StockResponseDTO;
import big_three.wms.service.BarcodeService;
import big_three.wms.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProductController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles = "ADMINISTRADOR")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private BarcodeService barcodeService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private static final String VALID_BODY = """
            {"nombreProducto": "Producto", "descripcionProducto": "Desc", "codigoBarras": "779123",
             "idProveedor": 1, "origenCodigoBarras": "FABRICANTE", "cantidadDisponible": 5, "cantidadPendiente": 0}
            """;

    private ProductResponseDTO response() {
        return new ProductResponseDTO(1L, "Producto", "Desc", "779123", 1L,
                "FABRICANTE", 5, 0, LocalDateTime.now());
    }

    @Test
    void create_validProduct_returns201() throws Exception {
        when(productService.create(any())).thenReturn(response());

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idProducto").value(1))
                .andExpect(jsonPath("$.origenCodigoBarras").value("FABRICANTE"));
    }

    @Test
    void create_invalidOrigen_returns400() throws Exception {
        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreProducto": "Producto", "descripcionProducto": "Desc",
                                 "idProveedor": 1, "origenCodigoBarras": "XYZ"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_negativeStock_returns400() throws Exception {
        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreProducto": "Producto", "descripcionProducto": "Desc",
                                 "idProveedor": 1, "origenCodigoBarras": "FABRICANTE", "cantidadDisponible": -1}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_duplicateBarcode_returns400WithError() throws Exception {
        when(productService.create(any()))
                .thenThrow(new IllegalArgumentException("Ya existe un producto con ese código de barras: 779123"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Ya existe un producto con ese código de barras: 779123"));
    }

    @Test
    void create_productNotFound_returns404WithError() throws Exception {
        when(productService.create(any()))
                .thenThrow(new NotFoundException("Proveedor no encontrado"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Proveedor no encontrado"));
    }

    @Test
    void create_dataIntegrityViolation_returns409WithoutSql() throws Exception {
        when(productService.create(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint \"producto_codigo_barras_key\""));

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("La operación entra en conflicto con datos existentes"));
    }

    @Test
    void create_stockConflict_returns409WithMessage() throws Exception {
        when(productService.create(any()))
                .thenThrow(new ConflictException("Stock disponible insuficiente para producto 1"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Stock disponible insuficiente para producto 1"));
    }

    @Test
    void create_unexpectedRuntime_returns500WithoutInternalDetail() throws Exception {
        when(productService.create(any())).thenThrow(new RuntimeException("NullPointer en ProductService linea 42"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Error interno del servidor"));
    }

    @Test
    void create_runtimeWithoutMessage_returns500WithGenericError() throws Exception {
        when(productService.create(any())).thenThrow(new RuntimeException());

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Error interno del servidor"));
    }

    @Test
    void list_returns200() throws Exception {
        when(productService.findAll()).thenReturn(List.of(response()));

        mockMvc.perform(get("/api/productos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombreProducto").value("Producto"));
    }

    @Test
    void search_returns200() throws Exception {
        when(productService.findById(1L)).thenReturn(response());

        mockMvc.perform(get("/api/productos/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idProducto").value(1));
    }

    @Test
    void update_returns200() throws Exception {
        when(productService.update(eq(1L), any())).thenReturn(response());

        mockMvc.perform(put("/api/productos/1")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk());
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/productos/1")
                        .with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    void delete_productWithAvailableStock_returns400() throws Exception {
        doThrow(new IllegalArgumentException("No se puede dar de baja un producto con stock disponible"))
                .when(productService).deleteById(1L);

        mockMvc.perform(delete("/api/productos/1")
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("No se puede dar de baja un producto con stock disponible"));
    }

    @Test
    void getStock_returns200() throws Exception {
        when(productService.findStockByIdProducto(1L))
                .thenReturn(new StockResponseDTO(1L, LocalDateTime.now(), 5, 0));

        mockMvc.perform(get("/api/productos/1/stock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cantidadDisponible").value(5));
    }

    @Test
    void updateStock_returns200() throws Exception {
        when(productService.updateStock(eq(1L), any()))
                .thenReturn(new StockResponseDTO(1L, LocalDateTime.now(), 9, 0));

        mockMvc.perform(put("/api/productos/1/stock")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cantidadDisponible": 9}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cantidadDisponible").value(9));
    }

    @Test
    void getBarcode_returns200Png() throws Exception {
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        when(barcodeService.getBarcodePng(1L)).thenReturn(png);

        mockMvc.perform(get("/api/productos/1/barcode"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(png));
    }

    @Test
    void getBarcode_productNotFound_returns404WithError() throws Exception {
        when(barcodeService.getBarcodePng(1L))
                .thenThrow(new NotFoundException("Producto no encontrado"));

        mockMvc.perform(get("/api/productos/1/barcode"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Producto no encontrado"));
    }

    @Test
    void reactivar_returns200() throws Exception {
        when(productService.reactivar(1L)).thenReturn(response());

        mockMvc.perform(post("/api/productos/1/reactivar").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idProducto").value(1));
    }

    @Test
    void create_barcodeOfDeletedProduct_returns409WithIdToReactivate() throws Exception {
        when(productService.create(any())).thenThrow(DadoDeBajaException.producto(5L, "779123"));

        mockMvc.perform(post("/api/productos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRODUCTO_DADO_DE_BAJA"))
                .andExpect(jsonPath("$.idProducto").value(5));
    }
}
