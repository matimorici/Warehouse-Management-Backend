package big_three.wms.controller;

import big_three.wms.config.SecurityConfig;
import big_three.wms.dto.report.ActividadOperarioDTO;
import big_three.wms.dto.report.BajaAuditoriaDTO;
import big_three.wms.dto.report.OrdenCompraResumenDTO;
import big_three.wms.dto.report.ProductoMasRetiradoDTO;
import big_three.wms.dto.report.ProductoSinRotacionDTO;
import big_three.wms.dto.report.ProductoUbicacionActualDTO;
import big_three.wms.dto.report.ProveedorRankingDTO;
import big_three.wms.dto.report.RetiroPorPeriodoDTO;
import big_three.wms.dto.report.StockBajoDTO;
import big_three.wms.dto.report.StockPorProveedorDTO;
import big_three.wms.dto.report.UbicacionOcupacionDTO;
import big_three.wms.model.Role;
import big_three.wms.exception.ConflictException;
import big_three.wms.service.ReportService;
import big_three.wms.service.ReporteRefrescoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReportController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles = "ADMINISTRADOR")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReportService reportService;

    @MockitoBean
    private ReporteRefrescoService reporteRefrescoService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void periodReport_includesDatosHastaHeader() throws Exception {
        when(reporteRefrescoService.datosHasta()).thenReturn(LocalDateTime.of(2026, 12, 7, 10, 30));
        when(reportService.findRetirosPorPeriodo(null, null, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes/retiros/por-periodo"))
                .andExpect(status().isOk())
                .andExpect(header().string(ReportController.HEADER_DATOS_HASTA, "2026-12-07T10:30"));
    }

    @Test
    void liveReport_hasNoDatosHastaHeader() throws Exception {
        when(reportService.findStockBajo(null)).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes/stock-bajo"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(ReportController.HEADER_DATOS_HASTA));
    }

    @Test
    void refrescar_returnsDatosHasta() throws Exception {
        when(reporteRefrescoService.refrescar()).thenReturn(LocalDateTime.of(2026, 12, 7, 11, 0));

        mockMvc.perform(post("/api/reportes/refrescar").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datosHasta").value("2026-12-07T11:00:00"));
    }

    @Test
    void refrescar_alreadyRunning_returns409() throws Exception {
        when(reporteRefrescoService.refrescar())
                .thenThrow(new ConflictException("Ya hay una actualización de reportes en curso"));

        mockMvc.perform(post("/api/reportes/refrescar").with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void stockBajo_returns200WithFields() throws Exception {
        when(reportService.findStockBajo(null)).thenReturn(List.of(new StockBajoDTO(
                1L, "Producto", "779123", 2L, "Proveedor", 3, 1, LocalDateTime.now())));

        mockMvc.perform(get("/api/reportes/stock-bajo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProducto").value(1))
                .andExpect(jsonPath("$[0].nombreProducto").value("Producto"))
                .andExpect(jsonPath("$[0].codigoBarras").value("779123"))
                .andExpect(jsonPath("$[0].idProveedor").value(2))
                .andExpect(jsonPath("$[0].razonSocial").value("Proveedor"))
                .andExpect(jsonPath("$[0].cantidadDisponible").value(3))
                .andExpect(jsonPath("$[0].cantidadPendiente").value(1));
    }

    @Test
    void stockBajo_withUmbral_passesItToService() throws Exception {
        when(reportService.findStockBajo(3)).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes/stock-bajo").param("umbral", "3"))
                .andExpect(status().isOk());
    }

    @Test
    void stockBajo_negativeUmbral_returns400() throws Exception {
        when(reportService.findStockBajo(-1))
                .thenThrow(new IllegalArgumentException("El umbral no puede ser negativo"));

        mockMvc.perform(get("/api/reportes/stock-bajo").param("umbral", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El umbral no puede ser negativo"));
    }

    @Test
    void stockBajo_nonNumericUmbral_returns400WithParameterName() throws Exception {
        mockMvc.perform(get("/api/reportes/stock-bajo").param("umbral", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El parámetro 'umbral' tiene un valor inválido"));
    }

    @Test
    void stockPorProveedor_returns200WithFields() throws Exception {
        when(reportService.findStockPorProveedor()).thenReturn(List.of(
                new StockPorProveedorDTO(1L, "Proveedor", 2L, 15L, 3L)));

        mockMvc.perform(get("/api/reportes/stock-por-proveedor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProveedor").value(1))
                .andExpect(jsonPath("$[0].razonSocial").value("Proveedor"))
                .andExpect(jsonPath("$[0].cantidadProductos").value(2))
                .andExpect(jsonPath("$[0].unidadesDisponibles").value(15))
                .andExpect(jsonPath("$[0].unidadesPendientes").value(3));
    }

    @Test
    void productosUbicacionActual_returns200WithFields() throws Exception {
        when(reportService.findProductosUbicacionActual(null)).thenReturn(List.of(
                new ProductoUbicacionActualDTO(1L, "Producto", "779123", 2L, "Estante A",
                        LocalDateTime.now())));

        mockMvc.perform(get("/api/reportes/productos/ubicacion-actual"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProducto").value(1))
                .andExpect(jsonPath("$[0].nombreProducto").value("Producto"))
                .andExpect(jsonPath("$[0].codigoBarras").value("779123"))
                .andExpect(jsonPath("$[0].idUbicacion").value(2))
                .andExpect(jsonPath("$[0].nombreUbicacion").value("Estante A"))
                .andExpect(jsonPath("$[0].fechaUltimoMovimiento").exists());
    }

    @Test
    void productosUbicacionActual_soloSinUbicar_passesTrue() throws Exception {
        when(reportService.findProductosUbicacionActual(true)).thenReturn(List.of(
                new ProductoUbicacionActualDTO(1L, "Producto", "779123", null, null, null)));

        mockMvc.perform(get("/api/reportes/productos/ubicacion-actual").param("soloSinUbicar", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idUbicacion").doesNotExist())
                .andExpect(jsonPath("$[0].nombreUbicacion").doesNotExist())
                .andExpect(jsonPath("$[0].fechaUltimoMovimiento").doesNotExist());
    }

    @Test
    void ubicacionesOcupacion_returns200WithFields() throws Exception {
        when(reportService.findUbicacionesOcupacion()).thenReturn(List.of(
                new UbicacionOcupacionDTO(1L, "Galpón Oeste", 4L)));

        mockMvc.perform(get("/api/reportes/ubicaciones/ocupacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idUbicacion").value(1))
                .andExpect(jsonPath("$[0].nombreUbicacion").value("Galpón Oeste"))
                .andExpect(jsonPath("$[0].cantidadProductos").value(4));
    }

    @Test
    void productosMasRetirados_returns200WithFields() throws Exception {
        when(reportService.findProductosMasRetirados(null, null, null)).thenReturn(List.of(
                new ProductoMasRetiradoDTO(1L, "Producto", "779123", false, 8L, 2L)));

        mockMvc.perform(get("/api/reportes/productos/mas-retirados"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProducto").value(1))
                .andExpect(jsonPath("$[0].nombreProducto").value("Producto"))
                .andExpect(jsonPath("$[0].codigoBarras").value("779123"))
                .andExpect(jsonPath("$[0].activo").value(false))
                .andExpect(jsonPath("$[0].unidadesRetiradas").value(8))
                .andExpect(jsonPath("$[0].cantidadOrdenes").value(2));
    }

    @Test
    void productosMasRetirados_withDatesAndLimit_passesThemToService() throws Exception {
        when(reportService.findProductosMasRetirados(
                LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), 5)).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes/productos/mas-retirados")
                        .param("from", "2026-03-10")
                        .param("to", "2026-03-12")
                        .param("limit", "5"))
                .andExpect(status().isOk());
    }

    @Test
    void productosMasRetirados_invalidLimit_returns400() throws Exception {
        when(reportService.findProductosMasRetirados(null, null, 0))
                .thenThrow(new IllegalArgumentException("El límite debe estar entre 1 y 100"));

        mockMvc.perform(get("/api/reportes/productos/mas-retirados").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El límite debe estar entre 1 y 100"));
    }

    @Test
    void productosMasRetirados_malformedFrom_returns400WithParameterName() throws Exception {
        mockMvc.perform(get("/api/reportes/productos/mas-retirados").param("from", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El parámetro 'from' tiene un valor inválido"));
    }

    @Test
    void productosSinRotacion_returns200WithFields() throws Exception {
        when(reportService.findProductosSinRotacion(null, null, null)).thenReturn(List.of(
                new ProductoSinRotacionDTO(2L, "Sin movimiento", "779999", 4,
                        LocalDateTime.of(2025, 12, 1, 9, 30))));

        mockMvc.perform(get("/api/reportes/productos/sin-rotacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProducto").value(2))
                .andExpect(jsonPath("$[0].nombreProducto").value("Sin movimiento"))
                .andExpect(jsonPath("$[0].codigoBarras").value("779999"))
                .andExpect(jsonPath("$[0].cantidadDisponible").value(4))
                .andExpect(jsonPath("$[0].ultimoRetiro").exists());
    }

    @Test
    void productosSinRotacion_withDatesAndSoloConStock_passesThemToService() throws Exception {
        when(reportService.findProductosSinRotacion(
                LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), false)).thenReturn(List.of());

        mockMvc.perform(get("/api/reportes/productos/sin-rotacion")
                        .param("from", "2026-03-10")
                        .param("to", "2026-03-12")
                        .param("soloConStock", "false"))
                .andExpect(status().isOk());
    }

    @Test
    void retirosPorPeriodo_returns200WithFields() throws Exception {
        when(reportService.findRetirosPorPeriodo(null, null, null)).thenReturn(List.of(
                new RetiroPorPeriodoDTO(LocalDate.of(2026, 3, 9), 2L, 7L)));

        mockMvc.perform(get("/api/reportes/retiros/por-periodo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].periodo").value("2026-03-09"))
                .andExpect(jsonPath("$[0].cantidadOrdenes").value(2))
                .andExpect(jsonPath("$[0].unidadesRetiradas").value(7));
    }

    @Test
    void retirosPorPeriodo_invalidAgrupacion_returns400() throws Exception {
        when(reportService.findRetirosPorPeriodo(null, null, "ANIO"))
                .thenThrow(new IllegalArgumentException("La agrupación debe ser DIA, SEMANA o MES"));

        mockMvc.perform(get("/api/reportes/retiros/por-periodo").param("agrupacion", "ANIO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("La agrupación debe ser DIA, SEMANA o MES"));
    }

    @Test
    void operariosActividad_returns200WithFields() throws Exception {
        when(reportService.findActividadOperarios(null, null)).thenReturn(List.of(
                new ActividadOperarioDTO(1L, "Ana", "Alvarez", "20-11111111-1", Role.OPERARIO,
                        false, 2L, 5L, 3L, LocalDateTime.of(2026, 3, 10, 10, 0))));

        mockMvc.perform(get("/api/reportes/operarios/actividad"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idUsuario").value(1))
                .andExpect(jsonPath("$[0].nombre").value("Ana"))
                .andExpect(jsonPath("$[0].apellido").value("Alvarez"))
                .andExpect(jsonPath("$[0].cuil").value("20-11111111-1"))
                .andExpect(jsonPath("$[0].rol").value("OPERARIO"))
                .andExpect(jsonPath("$[0].activo").value(false))
                .andExpect(jsonPath("$[0].cantidadRetiros").value(2))
                .andExpect(jsonPath("$[0].unidadesRetiradas").value(5))
                .andExpect(jsonPath("$[0].cantidadMovimientos").value(3))
                .andExpect(jsonPath("$[0].ultimaActividad").exists())
                .andExpect(jsonPath("$[0].contrasena").doesNotExist());
    }

    @Test
    void operariosActividad_malformedTo_returns400WithParameterName() throws Exception {
        mockMvc.perform(get("/api/reportes/operarios/actividad").param("to", "2026-13-40"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El parámetro 'to' tiene un valor inválido"));
    }

    @Test
    void ordenesCompraResumen_returns200WithFields() throws Exception {
        when(reportService.findOrdenesCompraResumen(null, null)).thenReturn(List.of(
                new OrdenCompraResumenDTO(1L, "Proveedor", true, 2L, 3L, 0L, 25L, 10L)));

        mockMvc.perform(get("/api/reportes/ordenes-compra/resumen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProveedor").value(1))
                .andExpect(jsonPath("$[0].razonSocial").value("Proveedor"))
                .andExpect(jsonPath("$[0].activo").value(true))
                .andExpect(jsonPath("$[0].ordenesPendientes").value(2))
                .andExpect(jsonPath("$[0].ordenesRecibidas").value(3))
                .andExpect(jsonPath("$[0].ordenesCanceladas").value(0))
                .andExpect(jsonPath("$[0].unidadesPedidas").value(25))
                .andExpect(jsonPath("$[0].unidadesRecibidas").value(10));
    }

    @Test
    void ordenesCompraResumen_fromAfterTo_returns400() throws Exception {
        when(reportService.findOrdenesCompraResumen(
                LocalDate.of(2026, 3, 12), LocalDate.of(2026, 3, 10)))
                .thenThrow(new IllegalArgumentException(
                        "La fecha 'from' no puede ser posterior a 'to'"));

        mockMvc.perform(get("/api/reportes/ordenes-compra/resumen")
                        .param("from", "2026-03-12")
                        .param("to", "2026-03-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("La fecha 'from' no puede ser posterior a 'to'"));
    }

    @Test
    void ordenesCompraResumen_malformedFrom_returns400WithParameterName() throws Exception {
        mockMvc.perform(get("/api/reportes/ordenes-compra/resumen").param("from", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El parámetro 'from' tiene un valor inválido"));
    }

    @Test
    void proveedoresRanking_returns200WithFields() throws Exception {
        when(reportService.findProveedoresRanking(null, null)).thenReturn(List.of(
                new ProveedorRankingDTO(1L, "Proveedor", false, 2L, 4.5, 3L, 2.35, 1L)));

        mockMvc.perform(get("/api/reportes/proveedores/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProveedor").value(1))
                .andExpect(jsonPath("$[0].razonSocial").value("Proveedor"))
                .andExpect(jsonPath("$[0].activo").value(false))
                .andExpect(jsonPath("$[0].cantidadValoraciones").value(2))
                .andExpect(jsonPath("$[0].promedioTiempoEntregaValorado").value(4.5))
                .andExpect(jsonPath("$[0].ordenesRecibidas").value(3))
                .andExpect(jsonPath("$[0].promedioDiasRecepcion").value(2.35))
                .andExpect(jsonPath("$[0].recibidasSinFecha").value(1));
    }

    @Test
    void proveedoresRanking_fromAfterTo_returns400() throws Exception {
        when(reportService.findProveedoresRanking(
                LocalDate.of(2026, 3, 12), LocalDate.of(2026, 3, 10)))
                .thenThrow(new IllegalArgumentException(
                        "La fecha 'from' no puede ser posterior a 'to'"));

        mockMvc.perform(get("/api/reportes/proveedores/ranking")
                        .param("from", "2026-03-12")
                        .param("to", "2026-03-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("La fecha 'from' no puede ser posterior a 'to'"));
    }

    @Test
    void proveedoresRanking_malformedTo_returns400WithParameterName() throws Exception {
        mockMvc.perform(get("/api/reportes/proveedores/ranking").param("to", "2026-13-40"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El parámetro 'to' tiene un valor inválido"));
    }

    @Test
    void auditoriaBajas_returns200WithFieldsAndNullUsuarioBaja() throws Exception {
        when(reportService.findBajasAuditoria(null, null, null, null)).thenReturn(List.of(
                new BajaAuditoriaDTO("USUARIO", 1L, "Ana Alvarez (20-11111111-1)",
                        LocalDateTime.of(2026, 3, 10, 15, 30), 2L, "Beto Benitez"),
                new BajaAuditoriaDTO("UBICACION", 3L, "Depósito viejo",
                        LocalDateTime.of(2026, 2, 1, 8, 0), null, null)));

        mockMvc.perform(get("/api/reportes/auditoria/bajas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].entidad").value("USUARIO"))
                .andExpect(jsonPath("$[0].idEntidad").value(1))
                .andExpect(jsonPath("$[0].descripcion").value("Ana Alvarez (20-11111111-1)"))
                .andExpect(jsonPath("$[0].fechaBaja").exists())
                .andExpect(jsonPath("$[0].idUsuarioBaja").value(2))
                .andExpect(jsonPath("$[0].usuarioBaja").value("Beto Benitez"))
                .andExpect(jsonPath("$[1].idUsuarioBaja").doesNotExist())
                .andExpect(jsonPath("$[1].usuarioBaja").doesNotExist());
    }

    @Test
    void auditoriaBajas_withParams_passesThemToService() throws Exception {
        when(reportService.findBajasAuditoria(
                LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), "PRODUCTO", 25))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/reportes/auditoria/bajas")
                        .param("from", "2026-03-10")
                        .param("to", "2026-03-12")
                        .param("entidad", "PRODUCTO")
                        .param("limit", "25"))
                .andExpect(status().isOk());
    }

    @Test
    void auditoriaBajas_invalidEntidad_returns400() throws Exception {
        when(reportService.findBajasAuditoria(null, null, "CLIENTE", null))
                .thenThrow(new IllegalArgumentException(
                        "La entidad debe ser USUARIO, PRODUCTO, PROVEEDOR, UBICACION, ORDEN_COMPRA u ORDEN_RETIRO"));

        mockMvc.perform(get("/api/reportes/auditoria/bajas").param("entidad", "CLIENTE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(
                        "La entidad debe ser USUARIO, PRODUCTO, PROVEEDOR, UBICACION, ORDEN_COMPRA u ORDEN_RETIRO"));
    }

    @Test
    void auditoriaBajas_malformedFrom_returns400WithParameterName() throws Exception {
        mockMvc.perform(get("/api/reportes/auditoria/bajas").param("from", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El parámetro 'from' tiene un valor inválido"));
    }
}
