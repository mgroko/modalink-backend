package org.mgroko.backend.admin.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mgroko.backend.admin.dto.AdminDashboardResumen;
import org.mgroko.backend.modelo.enums.EstadoProyecto;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class AdminDashboardPdfRendererTest {

    private static final LocalDateTime GENERADO_EN =
            LocalDateTime.of(2026, 12, 2, 17, 30, 0);

    private final AdminDashboardPdfRenderer renderer =
            new AdminDashboardPdfRenderer();

    @Test
    void generaReporteConEstadisticasActualesSinIncluirUsuarios() throws Exception {
        AdminDashboardResumen datos = new AdminDashboardResumen(
                100_000L,
                3L,
                14.3,
                List.of(),
                new AdminDashboardResumen.AdminProfesionDemandada(7L, "Fotógrafo", 11L),
                List.of(
                        new AdminDashboardResumen.AdminTopProvincia(1L, "Misiones", 46L),
                        new AdminDashboardResumen.AdminTopProvincia(2L, "Chaco", 2L)),
                List.of(new AdminDashboardResumen.AdminUltimoProyecto(
                        12L,
                        "Minion Fashion Show",
                        LocalDateTime.of(2026, 11, 25, 0, 0),
                        EstadoProyecto.PUBLICADO)));

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        renderer.render(datos, "Ada Lovelace", GENERADO_EN, salida);

        byte[] pdf = salida.toByteArray();
        assertThat(pdf).startsWith("%PDF".getBytes(StandardCharsets.US_ASCII));

        try (PdfReader reader = new PdfReader(pdf)) {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder texto = new StringBuilder();
            for (int pagina = 1; pagina <= reader.getNumberOfPages(); pagina++) {
                texto.append(extractor.getTextFromPage(pagina));
            }

            assertThat(texto.toString().replaceAll("\\s+", " ").trim())
                    .contains("Reporte de estadísticas")
                    .contains("PROYECTOS CONFIRMADOS")
                    .contains("PORCENTAJE CONFIRMADO")
                    .contains("14,3%")
                    .contains("Misiones")
                    .contains("46")
                    .contains("Fotógrafo")
                    .contains("11 perfiles activos")
                    .contains("Minion Fashion Show")
                    .contains("25/11/2026")
                    .contains("Cómo se mide este reporte")
                    .contains("Impreso por: Ada Lovelace")
                    .contains("Sistema: ModaLink")
                    .contains("Emitido el: 02/12/2026 17:30:00")
                    .contains("Impreso el 02/12/2026 17:30:00")
                    .doesNotContain("100000")
                    .doesNotContain("Usuarios registrados");
        }
    }

    @Test
    void generaReporteConEstadosVacios() throws Exception {
        AdminDashboardResumen datos = new AdminDashboardResumen(
                null,
                0L,
                0.0,
                List.of(),
                null,
                List.of(),
                List.of());

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        renderer.render(datos, "Ada Lovelace", GENERADO_EN, salida);

        try (PdfReader reader = new PdfReader(salida.toByteArray())) {
            String texto = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(texto)
                    .contains("Sin datos disponibles")
                    .contains("No hay proyectos para mostrar.");
        }
    }
}
