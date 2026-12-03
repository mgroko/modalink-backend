package org.mgroko.backend.conexiones.servicio;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.mgroko.backend.conexiones.modelo.EstadoRelacionPerfil;
import org.mgroko.backend.conexiones.modelo.RelacionPerfil;
import org.mgroko.backend.modelo.Conexion;
import org.mgroko.backend.modelo.SolicitudConexion;
import org.mgroko.backend.repositorio.ConexionRepository;
import org.mgroko.backend.repositorio.SolicitudConexionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calcula qué acción puede ejecutar el perfil activo sobre otro perfil:
 * conectarse, ver una solicitud enviada/recibida o abrir una conexión
 * existente.
 */
@Service
public class RelacionPerfilService {

    private final SolicitudConexionRepository solicitudConexionRepository;
    private final ConexionRepository conexionRepository;

    public RelacionPerfilService(
            SolicitudConexionRepository solicitudConexionRepository,
            ConexionRepository conexionRepository) {
        this.solicitudConexionRepository = solicitudConexionRepository;
        this.conexionRepository = conexionRepository;
    }

    @Transactional(readOnly = true)
    public RelacionPerfil obtener(Long idPerfilActivo, Long idPerfilObjetivo) {
        if (idPerfilActivo == null || idPerfilObjetivo == null
                || idPerfilActivo.equals(idPerfilObjetivo)) {
            return RelacionPerfil.ninguna();
        }

        Optional<Conexion> conexion = conexionRepository
                .findActivaEntre(idPerfilActivo, idPerfilObjetivo);

        if (conexion.isPresent()) {
            return new RelacionPerfil(
                    EstadoRelacionPerfil.CONECTADO,
                    null,
                    conexion.get().getIdConexion());
        }

        Optional<SolicitudConexion> pendiente = solicitudConexionRepository
                .findPendienteEntre(idPerfilActivo, idPerfilObjetivo);

        if (pendiente.isPresent()) {
            boolean enviada = pendiente.get().getPerfilRemitente()
                    .getIdPerfil()
                    .equals(idPerfilActivo);

            return new RelacionPerfil(
                    enviada
                            ? EstadoRelacionPerfil.SOLICITUD_ENVIADA
                            : EstadoRelacionPerfil.SOLICITUD_RECIBIDA,
                    pendiente.get().getIdSolicitudConexion(),
                    null);
        }

        return RelacionPerfil.ninguna();
    }

    /**
     * Calcula el estado de relación del perfil activo contra varios perfiles
     * objetivo usando dos consultas en bloque (conexiones activas y
     * solicitudes pendientes), en lugar de una consulta por perfil.
     *
     * @param idPerfilActivo     perfil desde el que se consulta
     * @param idsPerfilObjetivo  perfiles a evaluar (por ejemplo, una página de
     *                           resultados de búsqueda)
     * @return mapa idPerfilObjetivo → relación; los perfiles sin relación no
     *         aparecen en el mapa
     */
    @Transactional(readOnly = true)
    public Map<Long, RelacionPerfil> obtenerTodas(
            Long idPerfilActivo, Collection<Long> idsPerfilObjetivo) {

        Map<Long, RelacionPerfil> relaciones = new HashMap<>();
        if (idPerfilActivo == null
                || idsPerfilObjetivo == null
                || idsPerfilObjetivo.isEmpty()) {
            return relaciones;
        }

        Set<Long> objetivos = idsPerfilObjetivo.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        objetivos.remove(idPerfilActivo);

        if (objetivos.isEmpty()) {
            return relaciones;
        }

        for (Long idConectado : conexionRepository.buscarIdsContrapartesActivas(idPerfilActivo)) {
            if (objetivos.contains(idConectado)) {
                relaciones.put(idConectado, new RelacionPerfil(
                        EstadoRelacionPerfil.CONECTADO,
                        null,
                        null));
            }
        }

        for (var pendiente : solicitudConexionRepository.buscarPendientesContrapartes(idPerfilActivo)) {
            boolean enviada = pendiente.getIdRemitente().equals(idPerfilActivo);
            Long idContraparte = enviada
                    ? pendiente.getIdDestinatario()
                    : pendiente.getIdRemitente();

            if (!objetivos.contains(idContraparte) || relaciones.containsKey(idContraparte)) {
                continue;
            }

            relaciones.put(idContraparte, new RelacionPerfil(
                    enviada
                            ? EstadoRelacionPerfil.SOLICITUD_ENVIADA
                            : EstadoRelacionPerfil.SOLICITUD_RECIBIDA,
                    pendiente.getIdSolicitudConexion(),
                    null));
        }

        return relaciones;
    }
}
