package org.mgroko.backend.proyectos.especificacion;

import org.mgroko.backend.modelo.AsignacionActividad;
import org.mgroko.backend.modelo.RequerimientoActividad;
import org.mgroko.backend.modelo.enums.EstadoParticipacion;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Regla única de cupo disponible para requerimientos de actividad en
 * consultas con Criteria.
 *
 * <p>Un requerimiento necesita personal cuando la cantidad pedida supera la
 * cantidad de asignaciones activas. La regla replica el cálculo de
 * {@code CupoRequerimientoService} para actividades Pendientes o En curso:
 * solo cuentan las asignaciones de miembros con participación activa.</p>
 */
public final class RequerimientoCupoSpecifications {

    private RequerimientoCupoSpecifications() {
    }

    public static Predicate conCupoDisponible(
            CriteriaQuery<?> query,
            CriteriaBuilder cb,
            Root<RequerimientoActividad> root) {

        if (query == null) {
            return cb.conjunction();
        }

        Subquery<Long> subquery = query.subquery(Long.class);
        Root<AsignacionActividad> asignacion = subquery.from(AsignacionActividad.class);
        subquery.select(cb.count(asignacion));
        subquery.where(
                cb.equal(asignacion.get("requerimientoActividad"), root),
                cb.equal(asignacion.get("miembro").get("estadoParticipacion"),
                        EstadoParticipacion.ACTIVO));

        return cb.greaterThan(root.<Integer>get("cantidad").as(Long.class), subquery);
    }
}
