package org.mgroko.backend.admin.pdf;

import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.mgroko.backend.admin.dto.AdminDashboardResumen;
import org.mgroko.backend.auditoria.exception.ErrorGenerandoPdfException;
import org.mgroko.backend.common.pdf.ModaLinkPdfEstilos;
import org.mgroko.backend.common.pdf.ModaLinkPdfPageEvent;
import org.mgroko.backend.modelo.enums.EstadoProyecto;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AdminDashboardPdfRenderer {

    private static final Logger log =
            LoggerFactory.getLogger(AdminDashboardPdfRenderer.class);

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    public void render(
            AdminDashboardResumen datos,
            String generadoPor,
            LocalDateTime generadoEn,
            OutputStream salida) {
        Objects.requireNonNull(datos, "El resumen del dashboard es obligatorio.");
        Objects.requireNonNull(generadoPor, "El administrador que genera el PDF es obligatorio.");
        Objects.requireNonNull(generadoEn, "La fecha de generación es obligatoria.");
        Objects.requireNonNull(salida, "El destino del PDF es obligatorio.");

        Document document = new Document(PageSize.A4, 36f, 36f, 44f, 40f);

        try {
            PdfWriter writer = PdfWriter.getInstance(document, salida);
            writer.setPageEvent(new ModaLinkPdfPageEvent(
                    generadoEn,
                    "ModaLink · Reporte de estadísticas",
                    "Impreso el " + generadoEn.format(FECHA_HORA)));

            document.addTitle("Reporte de estadísticas · ModaLink");
            document.addAuthor("ModaLink");
            document.addSubject("Estadísticas del panel de administración");
            document.addCreator("ModaLink");
            document.open();

            document.add(encabezado(generadoPor, generadoEn));
            document.add(indicadores(datos));
            document.add(titulo("Actividad por provincia"));
            document.add(tablaProvincias(datos.topProvincias()));
            document.add(titulo("Indicadores destacados"));
            document.add(destacados(datos));
            document.add(titulo("Proyectos recientes"));
            document.add(tablaProyectos(datos.listaNuevosProyectos()));
            document.add(titulo("Cómo se mide este reporte"));
            document.add(leyenda(generadoEn, datos));
        } catch (DocumentException ex) {
            log.error("No se pudo generar el PDF de estadísticas del dashboard.", ex);
            throw new ErrorGenerandoPdfException(
                    "No se pudo generar el reporte de estadísticas.", ex);
        } finally {
            if (document.isOpen()) {
                try {
                    document.close();
                } catch (RuntimeException closeEx) {
                    log.error("Error cerrando el PDF de estadísticas del dashboard.", closeEx);
                }
            }
        }
    }

    private PdfPTable encabezado(String generadoPor, LocalDateTime generadoEn) {
        PdfPTable tabla = new PdfPTable(new float[]{1.8f, 1f});
        tabla.setWidthPercentage(100);
        tabla.setSpacingAfter(16);

        Paragraph marca = new Paragraph(
                "MODALINK · PANEL DE ADMINISTRACIÓN",
                ModaLinkPdfEstilos.fuenteGris(8, Font.BOLD));
        marca.setSpacingAfter(4);
        Paragraph nombre = new Paragraph(
                "Reporte de estadísticas",
                ModaLinkPdfEstilos.fuente(23, Font.BOLD));
        nombre.setLeading(27);

        PdfPCell titulo = new PdfPCell();
        titulo.addElement(marca);
        titulo.addElement(nombre);
        titulo.setBorder(Rectangle.BOTTOM);
        titulo.setBorderColorBottom(ModaLinkPdfEstilos.AZUL_OSCURO);
        titulo.setBorderWidthBottom(1.2f);
        titulo.setPadding(0);
        titulo.setPaddingBottom(10);

        Paragraph metadatos = new Paragraph(
                "Impreso por: " + generadoPor
                        + "\nSistema: ModaLink"
                        + "\nEmitido el: " + generadoEn.format(FECHA_HORA),
                ModaLinkPdfEstilos.fuenteGris(8, Font.NORMAL));
        metadatos.setAlignment(Element.ALIGN_RIGHT);
        metadatos.setLeading(11);

        PdfPCell fecha = new PdfPCell(metadatos);
        fecha.setBorder(Rectangle.BOTTOM);
        fecha.setBorderColorBottom(ModaLinkPdfEstilos.AZUL_OSCURO);
        fecha.setBorderWidthBottom(1.2f);
        fecha.setVerticalAlignment(Element.ALIGN_BOTTOM);
        fecha.setHorizontalAlignment(Element.ALIGN_RIGHT);
        fecha.setPadding(0);
        fecha.setPaddingBottom(10);

        tabla.addCell(titulo);
        tabla.addCell(fecha);
        return tabla;
    }

    private PdfPTable indicadores(AdminDashboardResumen datos) {
        PdfPTable tabla = new PdfPTable(new float[]{1f, 1f});
        tabla.setWidthPercentage(100);
        tabla.setSpacingAfter(14);

        tabla.addCell(tarjetaIndicador(
                "PROYECTOS CONFIRMADOS",
                numero(datos.proyectosConfirmados())));
        tabla.addCell(tarjetaIndicador(
                "PORCENTAJE CONFIRMADO",
                porcentaje(datos.porcentajeConfirmados())));
        return tabla;
    }

    private PdfPCell tarjetaIndicador(String etiqueta, String valor) {
        PdfPCell celda = new PdfPCell();
        celda.addElement(new Paragraph(
                etiqueta, ModaLinkPdfEstilos.fuenteGris(8, Font.BOLD)));
        Paragraph numero = new Paragraph(
                valor, ModaLinkPdfEstilos.fuenteAzul(24, Font.BOLD));
        numero.setSpacingBefore(5);
        celda.addElement(numero);
        celda.setBackgroundColor(ModaLinkPdfEstilos.FONDO);
        celda.setBorderColor(ModaLinkPdfEstilos.BORDE);
        celda.setPadding(12);
        return celda;
    }

    private PdfPTable tablaProvincias(
            List<AdminDashboardResumen.AdminTopProvincia> provincias) {
        PdfPTable tabla = new PdfPTable(new float[]{4f, 1f});
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        tabla.setSpacingAfter(12);
        tabla.addCell(celdaEncabezado("Provincia"));
        tabla.addCell(celdaEncabezado("Actividad"));

        if (provincias == null || provincias.isEmpty()) {
            PdfPCell vacio = celdaCuerpo("Sin datos disponibles.");
            vacio.setColspan(2);
            tabla.addCell(vacio);
            return tabla;
        }

        for (AdminDashboardResumen.AdminTopProvincia provincia : provincias) {
            tabla.addCell(celdaCuerpo(texto(provincia.nombreProvincia(), "—")));
            PdfPCell total = celdaCuerpo(numero(provincia.totalActividad()));
            total.setHorizontalAlignment(Element.ALIGN_RIGHT);
            tabla.addCell(total);
        }
        return tabla;
    }

    private PdfPTable destacados(AdminDashboardResumen datos) {
        PdfPTable tabla = new PdfPTable(new float[]{1f, 1f});
        tabla.setWidthPercentage(100);
        tabla.setSpacingAfter(12);

        AdminDashboardResumen.AdminTopProvincia provincia =
                datos.topProvincias() == null || datos.topProvincias().isEmpty()
                        ? null
                        : datos.topProvincias().get(0);
        String nombreProvincia = provincia == null
                ? "Sin datos disponibles"
                : texto(provincia.nombreProvincia(), "Sin datos disponibles");
        String totalProvincia = provincia == null
                ? "Sin datos disponibles"
                : numero(provincia.totalActividad()) + " registros de actividad";

        AdminDashboardResumen.AdminProfesionDemandada profesion =
                datos.profesionMasDemandada();
        String nombreProfesion = profesion == null
                ? "Sin datos disponibles"
                : texto(profesion.nombreProfesion(), "Sin datos disponibles");
        String totalProfesion = profesion == null
                ? "Sin datos disponibles"
                : numero(profesion.totalPerfiles()) + " perfiles activos";

        tabla.addCell(tarjetaDestacada(
                "PROVINCIA CON MÁS ACTIVIDAD", nombreProvincia, totalProvincia));
        tabla.addCell(tarjetaDestacada(
                "PROFESIÓN CON MÁS PERFILES ACTIVOS", nombreProfesion, totalProfesion));
        return tabla;
    }

    private PdfPCell tarjetaDestacada(String etiqueta, String valor, String detalle) {
        PdfPCell celda = new PdfPCell();
        celda.addElement(new Paragraph(
                etiqueta, ModaLinkPdfEstilos.fuenteGris(8, Font.BOLD)));
        Paragraph destacado = new Paragraph(
                valor, ModaLinkPdfEstilos.fuenteAzul(15, Font.BOLD));
        destacado.setSpacingBefore(5);
        celda.addElement(destacado);
        Paragraph descripcion = new Paragraph(
                detalle, ModaLinkPdfEstilos.fuenteGris(8, Font.NORMAL));
        descripcion.setSpacingBefore(3);
        celda.addElement(descripcion);
        celda.setBorderColor(ModaLinkPdfEstilos.BORDE);
        celda.setPadding(10);
        return celda;
    }

    private PdfPTable tablaProyectos(
            List<AdminDashboardResumen.AdminUltimoProyecto> proyectos) {
        PdfPTable tabla = new PdfPTable(new float[]{1.2f, 4f, 1.5f});
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        tabla.setSpacingAfter(12);
        tabla.addCell(celdaEncabezado("Fecha de inicio"));
        tabla.addCell(celdaEncabezado("Proyecto"));
        tabla.addCell(celdaEncabezado("Estado"));

        if (proyectos == null || proyectos.isEmpty()) {
            PdfPCell vacio = celdaCuerpo("No hay proyectos para mostrar.");
            vacio.setColspan(3);
            tabla.addCell(vacio);
            return tabla;
        }

        for (AdminDashboardResumen.AdminUltimoProyecto proyecto : proyectos) {
            tabla.addCell(celdaCuerpo(fecha(proyecto.fechaInicio())));
            tabla.addCell(celdaCuerpo(texto(proyecto.nombre(), "—")));
            tabla.addCell(celdaCuerpo(estadoAmigable(proyecto.estado())));
        }
        return tabla;
    }

    private Paragraph leyenda(
            LocalDateTime generadoEn,
            AdminDashboardResumen datos) {
        Paragraph parrafo = new Paragraph();
        parrafo.setLeading(12);
        parrafo.setSpacingAfter(3);
        parrafo.add(new Phrase(
                "Corte: " + generadoEn.format(FECHA_HORA)
                        + ". Refleja los datos del dashboard al momento de emisión.",
                ModaLinkPdfEstilos.fuenteGris(8, Font.NORMAL)));
        parrafo.add(Chunk.NEWLINE);
        parrafo.add(new Phrase(
                "Porcentaje confirmado: proyectos CONFIRMADO sobre proyectos no BORRADOR.",
                ModaLinkPdfEstilos.fuenteGris(8, Font.NORMAL)));
        parrafo.add(Chunk.NEWLINE);
        parrafo.add(new Phrase(
                "Actividad provincial: perfiles activos más proyectos no BORRADOR por provincia. "
                        + "Se muestra el top "
                        + (datos.topProvincias() == null ? 0 : datos.topProvincias().size())
                        + ", ordenado por actividad descendente.",
                ModaLinkPdfEstilos.fuenteGris(8, Font.NORMAL)));
        parrafo.add(Chunk.NEWLINE);
        parrafo.add(new Phrase(
                "Profesión: cantidad de perfiles activos por profesión. "
                        + "Proyectos recientes: se excluyen borradores y se ordenan por fecha "
                        + "de inicio descendente.",
                ModaLinkPdfEstilos.fuenteGris(8, Font.NORMAL)));
        return parrafo;
    }

    private Paragraph titulo(String valor) {
        Paragraph titulo = new Paragraph(
                valor, ModaLinkPdfEstilos.fuenteAzul(13, Font.BOLD));
        titulo.setSpacingBefore(5);
        titulo.setSpacingAfter(6);
        return titulo;
    }

    private PdfPCell celdaEncabezado(String valor) {
        PdfPCell celda = new PdfPCell(new Phrase(
                valor, ModaLinkPdfEstilos.fuenteBlanca(8, Font.BOLD)));
        celda.setBackgroundColor(ModaLinkPdfEstilos.AZUL_OSCURO);
        celda.setBorder(Rectangle.NO_BORDER);
        celda.setPadding(7);
        return celda;
    }

    private PdfPCell celdaCuerpo(String valor) {
        PdfPCell celda = new PdfPCell(new Phrase(
                valor, ModaLinkPdfEstilos.fuente(9, Font.NORMAL)));
        celda.setBorderColor(ModaLinkPdfEstilos.BORDE);
        celda.setPadding(7);
        return celda;
    }

    private String porcentaje(Double valor) {
        if (valor == null) {
            return "—";
        }
        java.text.NumberFormat formato =
                java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR"));
        formato.setMaximumFractionDigits(1);
        return formato.format(valor) + "%";
    }

    private String numero(Number valor) {
        return valor == null ? "—" : valor.toString();
    }

    private String fecha(LocalDateTime valor) {
        return valor == null ? "—" : valor.format(FECHA);
    }

    private String texto(String valor, String alternativo) {
        return valor == null || valor.isBlank() ? alternativo : valor;
    }

    private String estadoAmigable(EstadoProyecto estado) {
        if (estado == null) {
            return "Sin estado";
        }
        return switch (estado) {
            case BORRADOR -> "Borrador";
            case PUBLICADO -> "Publicado";
            case CONFIRMADO -> "Confirmado";
            case FINALIZADO -> "Finalizado";
            case CANCELADO -> "Cancelado";
        };
    }
}
