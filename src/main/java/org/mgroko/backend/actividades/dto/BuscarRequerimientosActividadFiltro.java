package org.mgroko.backend.actividades.dto;

import java.util.List;

/**
 * Filtros de UC-73: búsqueda de requerimientos de actividad dentro de un
 * proyecto. El proyecto es obligatorio en la ruta, por lo que siempre existe
 * al menos un criterio de búsqueda.
 *
 * <p>{@code soloInvitables = true} limita el resultado a requerimientos que
 * todavía necesitan personal: actividades Pendientes o En curso y con cupo
 * disponible. Es el filtro que usa el flujo de UC-31 para no ofrecer
 * requerimientos ya cubiertos.</p>
 */
public record BuscarRequerimientosActividadFiltro(
        Long idActividad,
        Long idProfesion,
        Long idCaracteristica,
        Long idValorCaracteristica,
        List<Long> idsHabilidades,
        Boolean soloInvitables
) {

    /**
     * Constructor de compatibilidad con la firma anterior (sin filtro de
     * disponibilidad).
     */
    public BuscarRequerimientosActividadFiltro(
            Long idActividad,
            Long idProfesion,
            Long idCaracteristica,
            Long idValorCaracteristica,
            List<Long> idsHabilidades) {
        this(idActividad, idProfesion, idCaracteristica, idValorCaracteristica,
                idsHabilidades, null);
    }
}
