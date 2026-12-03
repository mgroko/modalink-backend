package org.mgroko.backend.admin.controlador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mgroko.backend.admin.dto.AdminDashboardResumen;
import org.mgroko.backend.admin.pdf.AdminDashboardPdfRenderer;
import org.mgroko.backend.admin.servicio.AdminDashboardService;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;

class AdminDashboardControllerTest {

    private AdminDashboardService dashboardService;
    private AdminDashboardPdfRenderer pdfRenderer;
    private AdminDashboardController controller;

    @BeforeEach
    void setUp() {
        dashboardService = org.mockito.Mockito.mock(AdminDashboardService.class);
        pdfRenderer = org.mockito.Mockito.mock(AdminDashboardPdfRenderer.class);
        Clock reloj = Clock.fixed(
                Instant.parse("2026-12-02T20:30:00Z"),
                ZoneOffset.UTC);
        controller = new AdminDashboardController(dashboardService, pdfRenderer, reloj);
    }

    @Test
    void imprimirReporteDevuelvePdfSinCacheYUsaLasDiezFilasDelDashboard() throws Exception {
        AdminDashboardResumen resumen = new AdminDashboardResumen(
                100_000L, 3L, 14.3, List.of(), null, List.of(), List.of());
        Authentication authentication = org.mockito.Mockito.mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn("42");
        when(dashboardService.obtenerResumen(10)).thenReturn(resumen);
        when(dashboardService.nombreAdministrador(42L)).thenReturn("Ada Lovelace");
        doAnswer(invocacion -> {
            OutputStream salida = invocacion.getArgument(3);
            salida.write("%PDF-1.4".getBytes(StandardCharsets.US_ASCII));
            return null;
        }).when(pdfRenderer).render(
                eq(resumen), eq("Ada Lovelace"), any(), any(OutputStream.class));

        var response = controller.imprimirReporte(authentication);

        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getHeaders().getFirst("Content-Disposition"))
                .contains("reporte_estadisticas_admin_20261202_203000.pdf");
        assertThat(response.getBody())
                .startsWith("%PDF".getBytes(StandardCharsets.US_ASCII));
        verify(dashboardService).obtenerResumen(10);
        verify(dashboardService).nombreAdministrador(42L);
    }
}
