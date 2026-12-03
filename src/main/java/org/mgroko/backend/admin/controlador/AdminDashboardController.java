package org.mgroko.backend.admin.controlador;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.mgroko.backend.admin.dto.AdminDashboardResumen;
import org.mgroko.backend.admin.pdf.AdminDashboardPdfRenderer;
import org.mgroko.backend.admin.servicio.AdminDashboardService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/admin")
@Validated
public class AdminDashboardController {

    private static final DateTimeFormatter FECHA_ARCHIVO =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final AdminDashboardService adminDashboardService;
    private final AdminDashboardPdfRenderer adminDashboardPdfRenderer;
    private final Clock reloj;

    public AdminDashboardController(
            AdminDashboardService adminDashboardService,
            AdminDashboardPdfRenderer adminDashboardPdfRenderer,
            Clock reloj) {
        this.adminDashboardService = adminDashboardService;
        this.adminDashboardPdfRenderer = adminDashboardPdfRenderer;
        this.reloj = reloj;
    }

    @GetMapping("/dashboard/resumen")
    @PreAuthorize("hasAuthority('VER_USUARIOS')")
    public AdminDashboardResumen obtenerResumen(
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {

        return adminDashboardService.obtenerResumen(size);
    }

    @GetMapping("/dashboard/reporte/pdf")
    @PreAuthorize("hasAuthority('VER_USUARIOS')")
    public ResponseEntity<byte[]> imprimirReporte(Authentication authentication) {
        LocalDateTime generadoEn = LocalDateTime.now(reloj);
        AdminDashboardResumen resumen = adminDashboardService.obtenerResumen(10);
        Long idAdministrador = Long.parseLong((String) authentication.getPrincipal());
        String nombreAdministrador = adminDashboardService.nombreAdministrador(idAdministrador);

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        adminDashboardPdfRenderer.render(resumen, nombreAdministrador, generadoEn, salida);

        String filename = "reporte_estadisticas_admin_"
                + generadoEn.format(FECHA_ARCHIVO) + ".pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(salida.toByteArray());
    }
}