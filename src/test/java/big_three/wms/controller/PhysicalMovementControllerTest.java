package big_three.wms.controller;

import big_three.wms.config.SecurityConfig;
import big_three.wms.dto.PageResponseDTO;
import big_three.wms.dto.PhysicalMovementResponseDTO;
import big_three.wms.service.PhysicalMovementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PhysicalMovementController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles = "ADMINISTRADOR")
class PhysicalMovementControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PhysicalMovementService movementService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private static final String VALID_BODY = """
            {"idProduct": 1, "idLocationFrom": 10, "idLocationTo": 20, "idUser": 30}
            """;

    private PhysicalMovementResponseDTO response() {
        return new PhysicalMovementResponseDTO(1L, LocalDateTime.of(2026, 9, 22, 10, 0), 10L, 20L, 30L);
    }

    @Test
    void create_valid_returns201() throws Exception {
        when(movementService.create(any())).thenReturn(response());

        mockMvc.perform(post("/api/movimientos-fisicos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idProduct").value(1))
                .andExpect(jsonPath("$.idLocationTo").value(20))
                .andExpect(jsonPath("$.idUser").value(30));
    }

    @Test
    void create_missingIdProduct_returns400() throws Exception {
        mockMvc.perform(post("/api/movimientos-fisicos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idLocationFrom": 10, "idLocationTo": 20, "idUser": 30}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_missingIdLocationTo_returns400() throws Exception {
        mockMvc.perform(post("/api/movimientos-fisicos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idProduct": 1, "idLocationFrom": 10, "idUser": 30}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_serviceThrows_returns400() throws Exception {
        when(movementService.create(any())).thenThrow(new IllegalArgumentException("Product not found"));

        mockMvc.perform(post("/api/movimientos-fisicos")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Product not found"));
    }

    private PageResponseDTO<PhysicalMovementResponseDTO> pagina() {
        return new PageResponseDTO<>(List.of(response()), 0, 50, 1, 1);
    }

    @Test
    void list_returnsPageWithDefaults() throws Exception {
        when(movementService.findAll(0, 50)).thenReturn(pagina());

        mockMvc.perform(get("/api/movimientos-fisicos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].idProduct").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void list_passesPageAndSize() throws Exception {
        when(movementService.findAll(3, 20)).thenReturn(pagina());

        mockMvc.perform(get("/api/movimientos-fisicos").param("page", "3").param("size", "20"))
                .andExpect(status().isOk());

        verify(movementService).findAll(3, 20);
    }

    @Test
    void list_byIdProduct_returns200() throws Exception {
        when(movementService.findByIdProduct(1L, 0, 50)).thenReturn(pagina());

        mockMvc.perform(get("/api/movimientos-fisicos").param("idProduct", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].idLocationTo").value(20));
    }

    @Test
    void list_byIdUser_returns200() throws Exception {
        when(movementService.findByIdUser(30L, 0, 50)).thenReturn(pagina());

        mockMvc.perform(get("/api/movimientos-fisicos").param("idUser", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].idUser").value(30));
    }

    @Test
    void list_byDateTimeRange_returns200() throws Exception {
        when(movementService.findByDateTimeRange(any(), any(), eq(0), eq(50))).thenReturn(pagina());

        mockMvc.perform(get("/api/movimientos-fisicos")
                        .param("from", "2026-09-01T00:00:00")
                        .param("to", "2026-09-30T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].idProduct").value(1));
    }

    @Test
    void list_onlyFrom_returns400() throws Exception {
        when(movementService.findByDateTimeRange(any(), any(), eq(0), eq(50)))
                .thenThrow(new IllegalArgumentException("Se requieren tanto fecha de inicio como de fin"));

        mockMvc.perform(get("/api/movimientos-fisicos").param("from", "2026-09-01T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Se requieren tanto fecha de inicio como de fin"));
    }

    @Test
    void list_invalidSize_returns400() throws Exception {
        when(movementService.findAll(0, 500))
                .thenThrow(new IllegalArgumentException("El tamaño de página debe estar entre 1 y 200"));

        mockMvc.perform(get("/api/movimientos-fisicos").param("size", "500"))
                .andExpect(status().isBadRequest());
    }
}
