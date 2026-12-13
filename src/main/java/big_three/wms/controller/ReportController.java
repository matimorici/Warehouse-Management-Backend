package big_three.wms.controller;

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
import big_three.wms.service.ReportService;
import big_three.wms.service.ReporteRefrescoService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reportes")
public class ReportController {

    /** Hasta cuándo están actualizados los datos de los reportes por período (ISO-8601). */
    public static final String HEADER_DATOS_HASTA = "X-Reporte-Datos-Hasta";

    private final ReportService reportService;
    private final ReporteRefrescoService reporteRefrescoService;

    public ReportController(ReportService reportService, ReporteRefrescoService reporteRefrescoService) {
        this.reportService = reportService;
        this.reporteRefrescoService = reporteRefrescoService;
    }

    // Los reportes por período leen totales precalculados (V9): el header indica de cuándo son.
    private <T> ResponseEntity<T> conDatosHasta(T body) {
        LocalDateTime datosHasta = reporteRefrescoService.datosHasta();
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.ok();
        if (datosHasta != null) {
            respuesta.header(HEADER_DATOS_HASTA, datosHasta.toString());
        }
        return respuesta.body(body);
    }

    /** Recalcula ya los reportes por período, sin esperar al cron. */
    @PostMapping("/refrescar")
    public ResponseEntity<Map<String, LocalDateTime>> refrescar() {
        return ResponseEntity.ok(Map.of("datosHasta", reporteRefrescoService.refrescar()));
    }

    @GetMapping("/stock-bajo")
    public ResponseEntity<List<StockBajoDTO>> stockBajo(
            @RequestParam(required = false) Integer umbral) {
        return ResponseEntity.ok(reportService.findStockBajo(umbral));
    }

    @GetMapping("/stock-por-proveedor")
    public ResponseEntity<List<StockPorProveedorDTO>> stockPorProveedor() {
        return ResponseEntity.ok(reportService.findStockPorProveedor());
    }

    @GetMapping("/productos/ubicacion-actual")
    public ResponseEntity<List<ProductoUbicacionActualDTO>> productosUbicacionActual(
            @RequestParam(required = false) Boolean soloSinUbicar) {
        return ResponseEntity.ok(reportService.findProductosUbicacionActual(soloSinUbicar));
    }

    @GetMapping("/ubicaciones/ocupacion")
    public ResponseEntity<List<UbicacionOcupacionDTO>> ubicacionesOcupacion() {
        return ResponseEntity.ok(reportService.findUbicacionesOcupacion());
    }

    @GetMapping("/productos/mas-retirados")
    public ResponseEntity<List<ProductoMasRetiradoDTO>> productosMasRetirados(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer limit) {
        return conDatosHasta(reportService.findProductosMasRetirados(from, to, limit));
    }

    @GetMapping("/productos/sin-rotacion")
    public ResponseEntity<List<ProductoSinRotacionDTO>> productosSinRotacion(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Boolean soloConStock) {
        return ResponseEntity.ok(reportService.findProductosSinRotacion(from, to, soloConStock));
    }

    @GetMapping("/retiros/por-periodo")
    public ResponseEntity<List<RetiroPorPeriodoDTO>> retirosPorPeriodo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String agrupacion) {
        return conDatosHasta(reportService.findRetirosPorPeriodo(from, to, agrupacion));
    }

    @GetMapping("/operarios/actividad")
    public ResponseEntity<List<ActividadOperarioDTO>> operariosActividad(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return conDatosHasta(reportService.findActividadOperarios(from, to));
    }

    @GetMapping("/ordenes-compra/resumen")
    public ResponseEntity<List<OrdenCompraResumenDTO>> ordenesCompraResumen(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return conDatosHasta(reportService.findOrdenesCompraResumen(from, to));
    }

    @GetMapping("/proveedores/ranking")
    public ResponseEntity<List<ProveedorRankingDTO>> proveedoresRanking(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return conDatosHasta(reportService.findProveedoresRanking(from, to));
    }

    @GetMapping("/auditoria/bajas")
    public ResponseEntity<List<BajaAuditoriaDTO>> auditoriaBajas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String entidad,
            @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(reportService.findBajasAuditoria(from, to, entidad, limit));
    }
}
