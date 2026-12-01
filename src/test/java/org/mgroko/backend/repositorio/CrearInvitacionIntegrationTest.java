package org.mgroko.backend.repositorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mgroko.backend.actividades.dto.ActividadResponse;
import org.mgroko.backend.actividades.dto.BuscarRequerimientosActividadFiltro;
import org.mgroko.backend.actividades.dto.CrearActividadRequest;
import org.mgroko.backend.actividades.dto.CrearRequerimientoActividadRequest;
import org.mgroko.backend.actividades.dto.RequerimientoActividadBusquedaResponse;
import org.mgroko.backend.actividades.enums.UnidadDuracion;
import org.mgroko.backend.actividades.servicio.BuscarRequerimientoActividadService;
import org.mgroko.backend.actividades.servicio.CrearActividadService;
import org.mgroko.backend.common.dto.PaginaResponse;
import org.mgroko.backend.invitaciones.dto.CrearInvitacionActividadBatchRequest;
import org.mgroko.backend.invitaciones.dto.CrearInvitacionActividadRequest;
import org.mgroko.backend.invitaciones.dto.CrearInvitacionGralBatchRequest;
import org.mgroko.backend.invitaciones.dto.CrearInvitacionGralRequest;
import org.mgroko.backend.perfiles.dto.AceptacionTerminosRequest;
import org.mgroko.backend.perfiles.exception.TerminosCondicionesException;
import org.mgroko.backend.invitaciones.dto.InvitacionBatchResponse;
import org.mgroko.backend.invitaciones.dto.InvitacionGestionadaResponse;
import org.mgroko.backend.invitaciones.dto.InvitacionResponse;
import org.mgroko.backend.invitaciones.dto.TipoInvitacion;
import org.mgroko.backend.invitaciones.exception.InvitacionNoPermitidaException;
import org.mgroko.backend.invitaciones.servicio.AceptarInvitacionService;
import org.mgroko.backend.invitaciones.servicio.CrearInvitacionBatchService;
import org.mgroko.backend.invitaciones.servicio.CrearInvitacionService;
import org.mgroko.backend.invitaciones.servicio.RechazarInvitacionService;
import org.mgroko.backend.modelo.Genero;
import org.mgroko.backend.modelo.Profesion;
import org.mgroko.backend.modelo.RolGlobal;
import org.mgroko.backend.modelo.Usuario;
import org.mgroko.backend.modelo.enums.Privacidad;
import org.mgroko.backend.perfiles.dto.CrearPerfilRequest;
import org.mgroko.backend.perfiles.dto.PerfilResponse;
import org.mgroko.backend.perfiles.servicio.CrearPerfilService;
import org.mgroko.backend.proyectos.dto.CancelarProyectoRequest;
import org.mgroko.backend.proyectos.dto.CrearMoodboardRequest;
import org.mgroko.backend.proyectos.dto.CrearProyectoRequest;
import org.mgroko.backend.proyectos.dto.CrearRequerimientoGralRequest;
import org.mgroko.backend.proyectos.dto.ProyectoResponse;
import org.mgroko.backend.proyectos.servicio.CancelarProyectoService;
import org.mgroko.backend.proyectos.servicio.CrearProyectoService;
import org.mgroko.backend.proyectos.servicio.PublicarProyectoService;
import org.mgroko.backend.ubicacion.dto.UbicacionRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integración de UC-31 y UC-73 contra PostgreSQL real.
 */
@SpringBootTest
@Transactional
class CrearInvitacionIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private UsuarioRepository usuarioRepository;
    @Autowired
    private RolGlobalRepository rolGlobalRepository;
    @Autowired
    private GeneroRepository generoRepository;
    @Autowired
    private ProfesionRepository profesionRepository;
    @Autowired
    private CrearPerfilService crearPerfilService;
    @Autowired
    private CrearProyectoService crearProyectoService;
    @Autowired
    private PublicarProyectoService publicarProyectoService;
    @Autowired
    private CrearActividadService crearActividadService;
    @Autowired
    private CrearInvitacionService crearInvitacionService;
    @Autowired
    private CrearInvitacionBatchService crearInvitacionBatchService;
    @Autowired
    private AceptarInvitacionService aceptarInvitacionService;
    @Autowired
    private RechazarInvitacionService rechazarInvitacionService;
    @Autowired
    private BuscarRequerimientoActividadService buscarRequerimientoActividadService;
    @Autowired
    private CancelarProyectoService cancelarProyectoService;
    @Autowired
    private RequerimientoActividadRepository requerimientoActividadRepository;
    @Autowired
    private RequerimientoGralProyectoRepository requerimientoGralProyectoRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private record PerfilCreado(Long idUsuario, Long idPerfil) {
    }

    @Test
    void general_publicado_persisteInvitacionYNotificaAlDestinatario() {
        PerfilCreado director = crearPerfil(
                "uc31.dir1@example.com", "88831001", "Directora UC31", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc31.dest1@example.com", "88831002", "Destinataria UC31", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC31 General");

        InvitacionResponse respuesta = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), "Te invito"));

        assertThat(respuesta.tipo()).isEqualTo(TipoInvitacion.GENERAL);
        assertThat(respuesta.estado().name()).isEqualTo("PENDIENTE");
        assertThat(respuesta.idProyecto()).isEqualTo(publicado.idProyecto());
        assertThat(respuesta.idRequerimientoGral()).isNull();
        assertThat(respuesta.idRequerimientoActividad()).isNull();
        assertThat(respuesta.mensaje()).isEqualTo("Te invito");

        Long invitaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_gral
                WHERE id_proyecto = ? AND id_perfil_destinatario = ?
                  AND id_requerimiento_gral IS NULL AND estado = 'PENDIENTE'
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(invitaciones).isEqualTo(1L);

        Long notificaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE id_usuario_destino = ? AND tipo = 'INVITACION_RECIBIDA'
                  AND entidad_tipo = 'INVITACION_GRAL' AND entidad_id = ?
                """, Long.class, destinatario.idUsuario(), respuesta.idInvitacion());
        assertThat(notificaciones).isEqualTo(1L);
    }

    @Test
    void batchGeneral_dosPerfiles_creaDosInvitacionesYNotificaciones() {
        PerfilCreado director = crearPerfil(
                "uc31.batch.dir1@example.com", "88831020", "Directora Batch UC31", "modelo");
        PerfilCreado destinatarioA = crearPerfil(
                "uc31.batch.dest1@example.com", "88831021", "Destinataria A Batch", "modelo");
        PerfilCreado destinatarioB = crearPerfil(
                "uc31.batch.dest2@example.com", "88831022", "Destinataria B Batch", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC31 Batch");

        InvitacionBatchResponse respuesta = crearInvitacionBatchService.invitarGeneral(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralBatchRequest(
                        List.of(destinatarioA.idPerfil(), destinatarioB.idPerfil()),
                        "Invitación multiple"));

        assertThat(respuesta.creadas()).hasSize(2);
        assertThat(respuesta.errores()).isEmpty();

        Long invitaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_gral WHERE id_proyecto = ?
                """, Long.class, publicado.idProyecto());
        assertThat(invitaciones).isEqualTo(2L);

        Long notificaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE tipo = 'INVITACION_RECIBIDA' AND id_proyecto = ?
                """, Long.class, publicado.idProyecto());
        assertThat(notificaciones).isEqualTo(2L);
    }

    @Test
    void batchGeneral_unPerfilDuplicado_creaElRestoYReportaError() {
        PerfilCreado director = crearPerfil(
                "uc31.batch.dir2@example.com", "88831023", "Directora Batch Dup", "modelo");
        PerfilCreado destinatarioA = crearPerfil(
                "uc31.batch.dest3@example.com", "88831024", "Destinataria A Dup", "modelo");
        PerfilCreado destinatarioB = crearPerfil(
                "uc31.batch.dest4@example.com", "88831025", "Destinataria B Dup", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC31 Batch Dup");

        crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatarioA.idPerfil(), null));

        InvitacionBatchResponse respuesta = crearInvitacionBatchService.invitarGeneral(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralBatchRequest(
                        List.of(destinatarioA.idPerfil(), destinatarioB.idPerfil()), null));

        assertThat(respuesta.creadas()).hasSize(1);
        assertThat(respuesta.errores()).hasSize(1);
        assertThat(respuesta.errores().getFirst().idPerfilDestinatario())
                .isEqualTo(destinatarioA.idPerfil());
        assertThat(respuesta.errores().getFirst().codigo())
                .isEqualTo(CrearInvitacionService.CODIGO_INVITACION_DUPLICADA);

        Long invitaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_gral WHERE id_proyecto = ?
                """, Long.class, publicado.idProyecto());
        assertThat(invitaciones).isEqualTo(2L);
    }

    @Test
    void batchActividad_dosPerfiles_creaDosInvitaciones() {
        PerfilCreado director = crearPerfil(
                "uc31.batch.dir3@example.com", "88831026", "Directora Batch Act", "modelo");
        PerfilCreado destinatarioA = crearPerfil(
                "uc31.batch.dest5@example.com", "88831027", "Destinataria A Act", "modelo");
        PerfilCreado destinatarioB = crearPerfil(
                "uc31.batch.dest6@example.com", "88831028", "Destinataria B Act", "modelo");

        ProyectoResponse publicado = publicarProyectoConActividad(
                director, "Desfile UC31 Batch Actividad");
        Long idRequerimiento = requerimientoDeActividad(publicado);

        InvitacionBatchResponse respuesta = crearInvitacionBatchService.invitarActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadBatchRequest(
                        idRequerimiento,
                        List.of(destinatarioA.idPerfil(), destinatarioB.idPerfil()),
                        null));

        assertThat(respuesta.creadas()).hasSize(2);
        assertThat(respuesta.errores()).isEmpty();

        Long invitaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_actividad
                WHERE id_requerimiento_act = ?
                """, Long.class, idRequerimiento);
        assertThat(invitaciones).isEqualTo(2L);
    }

    @Test
    void aceptarGeneralConRequerimiento_creaMiembroConsumeCupoYNotifica() {
        PerfilCreado director = crearPerfil(
                "uc28.dir1@example.com", "88828001", "Directora UC28", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest1@example.com", "88828002", "Destinataria UC28", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 General");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(
                        destinatario.idPerfil(), idRequerimiento, null));

        assertThat(invitacion.tipo()).isEqualTo(TipoInvitacion.REQUERIMIENTO_GENERAL);

        InvitacionGestionadaResponse respuesta = aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        assertThat(respuesta.tipo()).isEqualTo(TipoInvitacion.REQUERIMIENTO_GENERAL);
        assertThat(respuesta.estado()).isEqualTo(org.mgroko.backend.modelo.enums.EstadoSolicitud.ACEPTADA);
        assertThat(respuesta.idMiembro()).isNotNull();

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil(), idRequerimiento);
        assertThat(miembros).isEqualTo(1L);

        Long notificaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE id_usuario_destino = ? AND tipo = 'INVITACION_ACEPTADA'
                  AND entidad_tipo = 'INVITACION_GRAL' AND entidad_id = ?
                """, Long.class, director.idUsuario(), invitacion.idInvitacion());
        assertThat(notificaciones).isEqualTo(1L);

        Long pendientes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_gral
                WHERE id_requerimiento_gral = ? AND estado = 'PENDIENTE'
                """, Long.class, idRequerimiento);
        assertThat(pendientes).isZero();
    }

    @Test
    void aceptarGeneralSinRequerimiento_conCupo_vinculaRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2@example.com", "88828003", "Directora UC28 Libre", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2@example.com", "88828004", "Destinataria UC28 Libre", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 Libre");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));

        assertThat(invitacion.tipo()).isEqualTo(TipoInvitacion.GENERAL);

        InvitacionGestionadaResponse respuesta = aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        assertThat(respuesta.tipo()).isEqualTo(TipoInvitacion.GENERAL);

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil(),
                idRequerimiento);
        assertThat(miembros).isEqualTo(1L);

        Long cubiertos = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, idRequerimiento);
        assertThat(cubiertos).isEqualTo(1L);

        Long requerimientos = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM requerimiento_gral_proyecto
                WHERE id_proyecto = ?
                """, Long.class, publicado.idProyecto());
        assertThat(requerimientos).isEqualTo(1L);
    }

    @Test
    void aceptarGeneralSinRequerimiento_alLlenarCupo_rechazaPostulacionesPendientes() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2p@example.com", "88828037", "Directora UC28 Rechazo", "modelo");
        PerfilCreado postulante = crearPerfil(
                "uc28.dest2p@example.com", "88828038", "Postulante UC28 Rechazo", "modelo");
        PerfilCreado invitado = crearPerfil(
                "uc28.dest2q@example.com", "88828039", "Modelo UC28 Rechazo", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 Rechazo");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        jdbcTemplate.update("""
                INSERT INTO postulacion_gral
                    (id_perfil, id_requerimiento_gral, estado, fecha_postulacion)
                VALUES (?, ?, 'PENDIENTE', NOW())
                """, postulante.idPerfil(), idRequerimiento);

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(invitado.idPerfil(), null));
        aceptarInvitacionService.aceptarGeneral(
                invitado.idUsuario(), invitado.idPerfil(), invitacion.idInvitacion());

        String estado = jdbcTemplate.queryForObject("""
                SELECT estado FROM postulacion_gral
                WHERE id_perfil = ? AND id_requerimiento_gral = ?
                """, String.class, postulante.idPerfil(), idRequerimiento);
        assertThat(estado).isEqualTo("RECHAZADA");
    }

    @Test
    void aceptarGeneralSinRequerimiento_conCupoSatisfecho_creaMiembroSinRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2b@example.com", "88828013", "Directora UC28 Lleno", "modelo");
        PerfilCreado primero = crearPerfil(
                "uc28.dest2b@example.com", "88828014", "Modelo UC28 Lleno", "modelo");
        PerfilCreado segundo = crearPerfil(
                "uc28.dest2c@example.com", "88828015", "Modelo UC28 Extra", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 Lleno");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        InvitacionResponse primera = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(primero.idPerfil(), idRequerimiento, null));
        aceptarInvitacionService.aceptarGeneral(
                primero.idUsuario(), primero.idPerfil(), primera.idInvitacion());

        InvitacionResponse segunda = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(segundo.idPerfil(), null));
        aceptarInvitacionService.aceptarGeneral(
                segundo.idUsuario(), segundo.idPerfil(), segunda.idInvitacion());

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral IS NULL AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), segundo.idPerfil());
        assertThat(miembros).isEqualTo(1L);

        Long cubiertos = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, idRequerimiento);
        assertThat(cubiertos).isEqualTo(1L);
    }

    @Test
    void aceptarGeneralSinRequerimiento_sinRequerimientoGeneral_creaMiembroSinRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2d@example.com", "88828016", "Directora UC28 Sin General", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2d@example.com", "88828017", "Modelo UC28 Sin General", "modelo");

        ProyectoResponse publicado = publicarProyectoConActividad(
                director, "Desfile UC28 Sin General");

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));
        aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral IS NULL AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(miembros).isEqualTo(1L);
    }

    @Test
    void aceptarGeneralSinRequerimiento_dosRequerimientosMismaProfesion_vinculaPrimero() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2e@example.com", "88828018", "Directora UC28 Dos", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2e@example.com", "88828019", "Modelo UC28 Dos", "modelo");

        ProyectoResponse publicado = publicarProyectoConDosRequerimientosGral(
                director, "Desfile UC28 Dos");

        // La respuesta de publicación no garantiza el orden de la lista. El
        // servicio vincula el requerimiento de menor ID, así que el test debe
        // ordenar por ID antes de identificar cuál es el "primero".
        var requerimientos = publicado.requerimientosGral().stream()
                .sorted((a, b) -> a.idRequerimientoGral()
                        .compareTo(b.idRequerimientoGral()))
                .toList();
        Long primero = requerimientos.get(0).idRequerimientoGral();
        Long segundo = requerimientos.get(1).idRequerimientoGral();

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));
        aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        Long vinculadosPrimero = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, primero);
        Long vinculadosSegundo = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, segundo);

        assertThat(vinculadosPrimero).isEqualTo(1L);
        assertThat(vinculadosSegundo).isZero();
    }

    @Test
    void aceptarGeneralConRequerimientoLleno_vinculaOtroCompatible() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2f@example.com", "88828020", "Directora UC28 Fallback", "modelo");
        PerfilCreado modeloUno = crearPerfil(
                "uc28.dest2f@example.com", "88828021", "Modelo UC28 Fallback Uno", "modelo");
        PerfilCreado modeloDos = crearPerfil(
                "uc28.dest2g@example.com", "88828022", "Modelo UC28 Fallback Dos", "modelo");

        ProyectoResponse publicado = publicarProyectoConDosRequerimientosGral(
                director, "Desfile UC28 Fallback");
        Long primero = publicado.requerimientosGral().get(0).idRequerimientoGral();
        Long segundo = publicado.requerimientosGral().get(1).idRequerimientoGral();

        InvitacionResponse invitacionPrimero = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(modeloUno.idPerfil(), primero, null));
        aceptarInvitacionService.aceptarGeneral(
                modeloUno.idUsuario(), modeloUno.idPerfil(), invitacionPrimero.idInvitacion());

        InvitacionResponse invitacionSegundo = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(modeloDos.idPerfil(), primero, null));
        aceptarInvitacionService.aceptarGeneral(
                modeloDos.idUsuario(), modeloDos.idPerfil(), invitacionSegundo.idInvitacion());

        Long vinculadosSegundo = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, segundo);
        assertThat(vinculadosSegundo).isEqualTo(1L);
    }

    @Test
    void aceptarGeneralConRequerimientoLleno_sinOtroCompatible_creaMiembroSinRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2k@example.com", "88828029", "Directora UC28 Sin Compatible", "modelo");
        PerfilCreado primero = crearPerfil(
                "uc28.dest2k@example.com", "88828030", "Modelo UC28 Sin Compatible Uno", "modelo");
        PerfilCreado segundo = crearPerfil(
                "uc28.dest2l@example.com", "88828031", "Modelo UC28 Sin Compatible Dos", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 Sin Compatible");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        InvitacionResponse invitacionPrimero = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(primero.idPerfil(), idRequerimiento, null));
        aceptarInvitacionService.aceptarGeneral(
                primero.idUsuario(), primero.idPerfil(), invitacionPrimero.idInvitacion());

        InvitacionResponse invitacionSegundo = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(segundo.idPerfil(), idRequerimiento, null));
        aceptarInvitacionService.aceptarGeneral(
                segundo.idUsuario(), segundo.idPerfil(), invitacionSegundo.idInvitacion());

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral IS NULL AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), segundo.idPerfil());
        assertThat(miembros).isEqualTo(1L);
    }

    @Test
    void aceptarGeneralConRequerimientoArchivado_creaMiembroSinRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2m@example.com", "88828032", "Directora UC28 Archivado", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2m@example.com", "88828033", "Modelo UC28 Archivado", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 Archivado");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), idRequerimiento, null));

        var requerimiento = requerimientoGralProyectoRepository
                .findById(idRequerimiento).orElseThrow();
        requerimiento.setFechaArchivado(LocalDateTime.now());
        requerimientoGralProyectoRepository.saveAndFlush(requerimiento);

        aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral IS NULL AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(miembros).isEqualTo(1L);
    }

    @Test
    void aceptarInvitacionActividad_conRequerimientoGeneralSatisfecho_creaSinRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2n@example.com", "88828034", "Directora UC28 Act Llena", "modelo");
        PerfilCreado modeloGeneral = crearPerfil(
                "uc28.dest2n@example.com", "88828035", "Modelo UC28 Act Llena General", "modelo");
        PerfilCreado destinatarioActividad = crearPerfil(
                "uc28.dest2o@example.com", "88828036", "Modelo UC28 Act Llena Actividad", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGralYActividad(
                director, "Desfile UC28 Act Llena");
        Long idGeneral = publicado.requerimientosGral().get(0).idRequerimientoGral();
        Long idActividad = requerimientoDeActividad(publicado);

        InvitacionResponse invitacionGeneral = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(modeloGeneral.idPerfil(), idGeneral, null));
        aceptarInvitacionService.aceptarGeneral(
                modeloGeneral.idUsuario(), modeloGeneral.idPerfil(),
                invitacionGeneral.idInvitacion());

        InvitacionResponse invitacionActividad = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadRequest(
                        idActividad, destinatarioActividad.idPerfil(), null));
        aceptarInvitacionService.aceptarActividad(
                destinatarioActividad.idUsuario(), destinatarioActividad.idPerfil(),
                invitacionActividad.idInvitacion());

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral IS NULL AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), destinatarioActividad.idPerfil());
        assertThat(miembros).isEqualTo(1L);
    }

    @Test
    void aceptarGeneralSinRequerimiento_proyectoSinPostulaciones_vinculaIgual() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2h@example.com", "88828023", "Directora UC28 Sin Postulacion", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2h@example.com", "88828024", "Modelo UC28 Sin Postulacion", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGralSinPostulacion(
                director, "Desfile UC28 Sin Postulacion");
        Long idRequerimiento = publicado.requerimientosGral().get(0).idRequerimientoGral();

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));
        aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        Long cubiertos = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, idRequerimiento);
        assertThat(cubiertos).isEqualTo(1L);
    }

    @Test
    void aceptarInvitacionActividad_vinculaRequerimientoGeneralCompatible() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2i@example.com", "88828025", "Directora UC28 Actividad", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2i@example.com", "88828026", "Modelo UC28 Actividad", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGralYActividad(
                director, "Desfile UC28 Actividad");
        Long idGeneral = publicado.requerimientosGral().get(0).idRequerimientoGral();
        Long idActividad = requerimientoDeActividad(publicado);

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadRequest(idActividad, destinatario.idPerfil(), null));
        aceptarInvitacionService.aceptarActividad(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        Long vinculadosGeneral = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_requerimiento_gral = ? AND estado_participacion = 'ACTIVO'
                """, Long.class, idGeneral);
        Long asignaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM asignacion_actividad aa
                JOIN miembros_proyecto mp ON mp.id_miembro = aa.id_miembro
                WHERE mp.id_perfil = ? AND aa.id_requerimiento_act = ?
                """, Long.class, destinatario.idPerfil(), idActividad);

        assertThat(vinculadosGeneral).isEqualTo(1L);
        assertThat(asignaciones).isEqualTo(1L);
    }

    @Test
    void aceptarInvitacionActividad_sinRequerimientoGeneral_creaMembresiaSinRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir2j@example.com", "88828027", "Directora UC28 Actividad Libre", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest2j@example.com", "88828028", "Modelo UC28 Actividad Libre", "modelo");

        ProyectoResponse publicado = publicarProyectoConActividad(
                director, "Desfile UC28 Actividad Libre");
        Long idActividad = requerimientoDeActividad(publicado);

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadRequest(idActividad, destinatario.idPerfil(), null));
        aceptarInvitacionService.aceptarActividad(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                  AND id_requerimiento_gral IS NULL AND estado_participacion = 'ACTIVO'
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(miembros).isEqualTo(1L);
    }

    @Test
    void aceptarActividad_creaAsignacionYRechazaPendientesDelRequerimiento() {
        PerfilCreado director = crearPerfil(
                "uc28.dir3@example.com", "88828005", "Directora UC28 Act", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest3@example.com", "88828006", "Destinataria UC28 Act", "modelo");
        PerfilCreado otroDestinatario = crearPerfil(
                "uc28.dest4@example.com", "88828007", "Otra UC28 Act", "modelo");

        ProyectoResponse publicado = publicarProyectoConActividad(
                director, "Desfile UC28 Actividad");
        Long idRequerimiento = requerimientoDeActividad(publicado);

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadRequest(
                        idRequerimiento, destinatario.idPerfil(), null));

        InvitacionResponse otraInvitacion = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadRequest(
                        idRequerimiento, otroDestinatario.idPerfil(), null));

        InvitacionGestionadaResponse respuesta = aceptarInvitacionService.aceptarActividad(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        assertThat(respuesta.estado()).isEqualTo(org.mgroko.backend.modelo.enums.EstadoSolicitud.ACEPTADA);
        assertThat(respuesta.idAsignacionActividad()).isNotNull();

        Long asignaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM asignacion_actividad
                WHERE id_requerimiento_act = ?
                """, Long.class, idRequerimiento);
        assertThat(asignaciones).isEqualTo(1L);

        Long pendientes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_actividad
                WHERE id_requerimiento_act = ? AND estado = 'PENDIENTE'
                """, Long.class, idRequerimiento);
        assertThat(pendientes).isZero();

        String estadoOtra = jdbcTemplate.queryForObject("""
                SELECT estado FROM invitacion_actividad WHERE id_invitacion = ?
                """, String.class, otraInvitacion.idInvitacion());
        assertThat(estadoOtra).isEqualTo("RECHAZADA");

        Long notificacionOtra = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE id_usuario_destino = ? AND tipo = 'INVITACION_RECHAZADA'
                  AND entidad_tipo = 'INVITACION_ACTIVIDAD' AND entidad_id = ?
                """, Long.class, otroDestinatario.idUsuario(), otraInvitacion.idInvitacion());
        assertThat(notificacionOtra).isEqualTo(1L);
    }

    @Test
    void rechazarGeneral_marcaRechazadaYNotificaAlDirector() {
        PerfilCreado director = crearPerfil(
                "uc28.dir4@example.com", "88828008", "Directora UC28 Rechazo", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc28.dest5@example.com", "88828009", "Destinataria UC28 Rechazo", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC28 Rechazo");

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));

        InvitacionGestionadaResponse respuesta = rechazarInvitacionService.rechazarGeneral(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());

        assertThat(respuesta.estado()).isEqualTo(org.mgroko.backend.modelo.enums.EstadoSolicitud.RECHAZADA);
        assertThat(respuesta.idMiembro()).isNull();

        Long notificaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE id_usuario_destino = ? AND tipo = 'INVITACION_RECHAZADA'
                  AND entidad_tipo = 'INVITACION_GRAL' AND entidad_id = ?
                """, Long.class, director.idUsuario(), invitacion.idInvitacion());
        assertThat(notificaciones).isEqualTo(1L);

        Long miembros = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(miembros).isZero();
    }

    @Test
    void general_conInvitacionPendiente_lanzaConflictoYNoDuplica() {
        PerfilCreado director = crearPerfil(
                "uc31.dir2@example.com", "88831003", "Directora Dup UC31", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc31.dest2@example.com", "88831004", "Destinataria Dup UC31", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC31 Dup");

        crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));

        assertThatThrownBy(() -> crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null)))
                .isInstanceOf(InvitacionNoPermitidaException.class)
                .hasMessageContaining("invitación activa");

        Long invitaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_gral
                WHERE id_proyecto = ? AND id_perfil_destinatario = ?
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(invitaciones).isEqualTo(1L);
    }

    @Test
    void actividad_persisteInvitacionAsociadaAlRequerimientoYNotifica() {
        PerfilCreado director = crearPerfil(
                "uc31.dir3@example.com", "88831005", "Directora Act UC31", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc31.dest3@example.com", "88831006", "Destinataria Act UC31", "modelo");

        ProyectoResponse publicado = publicarProyectoConActividad(
                director, "Desfile UC31 Actividad");
        Long idRequerimiento = requerimientoDeActividad(publicado);

        InvitacionResponse respuesta = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionActividadRequest(
                        idRequerimiento, destinatario.idPerfil(), null));

        assertThat(respuesta.tipo()).isEqualTo(TipoInvitacion.ACTIVIDAD);
        assertThat(respuesta.idRequerimientoActividad()).isEqualTo(idRequerimiento);
        assertThat(respuesta.idProyecto()).isEqualTo(publicado.idProyecto());

        Long invitaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM invitacion_actividad
                WHERE id_requerimiento_act = ? AND id_perfil_destinatario = ?
                  AND estado = 'PENDIENTE'
                """, Long.class, idRequerimiento, destinatario.idPerfil());
        assertThat(invitaciones).isEqualTo(1L);

        Long notificaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE id_usuario_destino = ? AND tipo = 'INVITACION_RECIBIDA'
                  AND entidad_tipo = 'INVITACION_ACTIVIDAD' AND entidad_id = ?
                """, Long.class, destinatario.idUsuario(), respuesta.idInvitacion());
        assertThat(notificaciones).isEqualTo(1L);
    }

    @Test
    void cancelarProyecto_rechazaInvitacionGeneralAsociadaAlProyecto() {
        PerfilCreado director = crearPerfil(
                "uc31.dir4@example.com", "88831007", "Directora Cancela UC31", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc31.dest4@example.com", "88831008", "Destinataria Cancela UC31", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC31 Cancelar");

        crearInvitacionService.invitarAProyecto(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), null));

        cancelarProyectoService.cancelar(
                director.idUsuario(), director.idPerfil(), publicado.idProyecto(),
                new CancelarProyectoRequest("Cancelación UC31"));

        String estado = jdbcTemplate.queryForObject("""
                SELECT estado FROM invitacion_gral
                WHERE id_proyecto = ? AND id_perfil_destinatario = ?
                """, String.class, publicado.idProyecto(), destinatario.idPerfil());
        assertThat(estado).isEqualTo("RECHAZADA");

        Long notificaciones = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion
                WHERE id_usuario_destino = ? AND tipo = 'INVITACION_RECHAZADA'
                  AND id_proyecto = ?
                """, Long.class, destinatario.idUsuario(), publicado.idProyecto());
        assertThat(notificaciones).isEqualTo(1L);
    }

    @Test
    void buscarRequerimientosActividad_devuelveLosDelProyecto() {
        PerfilCreado director = crearPerfil(
                "uc73.dir1@example.com", "88873001", "Directora UC73", "modelo");

        ProyectoResponse publicado = publicarProyectoConActividad(
                director, "Desfile UC73");

        PaginaResponse<RequerimientoActividadBusquedaResponse> pagina =
                buscarRequerimientoActividadService.buscar(
                        director.idPerfil(),
                        publicado.idProyecto(),
                        new BuscarRequerimientosActividadFiltro(
                                null, null, null, null, null),
                        0, 20, false);

        assertThat(pagina.contenido()).hasSize(1);
        assertThat(pagina.contenido().getFirst().idProyecto())
                .isEqualTo(publicado.idProyecto());
        assertThat(pagina.contenido().getFirst().nombreActividad())
                .isEqualTo("Prueba UC31");

        PaginaResponse<RequerimientoActividadBusquedaResponse> filtrada =
                buscarRequerimientoActividadService.buscar(
                        director.idPerfil(),
                        publicado.idProyecto(),
                        new BuscarRequerimientosActividadFiltro(
                                pagina.contenido().getFirst().idActividad(),
                                pagina.contenido().getFirst().idProfesion(),
                                null, null, null),
                        0, 20, false);

        assertThat(filtrada.contenido()).hasSize(1);
        assertThat(filtrada.contenido().getFirst().idRequerimiento())
                .isEqualTo(pagina.contenido().getFirst().idRequerimiento());

        PaginaResponse<RequerimientoActividadBusquedaResponse> porCaracteristica =
                buscarRequerimientoActividadService.buscar(
                        director.idPerfil(),
                        publicado.idProyecto(),
                        new BuscarRequerimientosActividadFiltro(
                                null, null, 1L, 1L, null),
                        0, 20, false);

        assertThat(porCaracteristica.contenido()).isEmpty();
    }

    @Test
    void buscarRequerimientosActividad_soloInvitables_filtraCubiertosYActividadesCerradas() {
        PerfilCreado director = crearPerfil(
                "uc73.inv.dir@example.com", "88873011", "Directora UC73 Invitables", "modelo");
        PerfilCreado modelo = crearPerfil(
                "uc73.inv.dest@example.com", "88873012", "Modelo UC73 Invitables", "modelo");

        // Cupo de 1 con una asignación activa: el requerimiento queda cubierto.
        ProyectoResponse cubierto = publicarProyectoConActividadCupo(
                director, "Desfile UC73 Cubierto", 1);
        Long idCubierto = requerimientoDeActividad(cubierto);
        aceptarInvitacionActividad(director, modelo, cubierto, idCubierto);

        // Sin el filtro se sigue viendo; con el filtro deja de ofrecerse.
        assertThat(buscarRequerimientos(director, cubierto.idProyecto(), false))
                .hasSize(1);
        assertThat(buscarRequerimientos(director, cubierto.idProyecto(), true))
                .isEmpty();

        // Cupo de 2 con una asignación activa: todavía falta una persona.
        ProyectoResponse parcial = publicarProyectoConActividadCupo(
                director, "Desfile UC73 Parcial", 2);
        Long idParcial = requerimientoDeActividad(parcial);
        aceptarInvitacionActividad(director, modelo, parcial, idParcial);

        List<RequerimientoActividadBusquedaResponse> invitablesParcial =
                buscarRequerimientos(director, parcial.idProyecto(), true);
        assertThat(invitablesParcial).hasSize(1);
        assertThat(invitablesParcial.getFirst().cubiertos()).isEqualTo(1L);
        assertThat(invitablesParcial.getFirst().faltantes()).isEqualTo(1);
        assertThat(invitablesParcial.getFirst().satisfecho()).isFalse();

        // El camino `todos=true` que usa el frontend aplica el mismo filtro.
        PaginaResponse<RequerimientoActividadBusquedaResponse> todos =
                buscarRequerimientoActividadService.buscar(
                        director.idPerfil(), parcial.idProyecto(),
                        new BuscarRequerimientosActividadFiltro(
                                null, null, null, null, null, true),
                        0, 0, true);
        assertThat(todos.contenido()).hasSize(1);

        // Una actividad finalizada nunca se ofrece, aunque tenga cupo libre.
        ProyectoResponse finalizada = publicarProyectoConActividadCupo(
                director, "Desfile UC73 Finalizada", 2);
        cambiarEstadoActividad(finalizada.idProyecto(), "FINALIZADA");
        assertThat(buscarRequerimientos(director, finalizada.idProyecto(), false))
                .hasSize(1);
        assertThat(buscarRequerimientos(director, finalizada.idProyecto(), true))
                .isEmpty();

        // Tampoco una actividad cancelada.
        ProyectoResponse cancelada = publicarProyectoConActividadCupo(
                director, "Desfile UC73 Cancelada", 2);
        cambiarEstadoActividad(cancelada.idProyecto(), "CANCELADA");
        assertThat(buscarRequerimientos(director, cancelada.idProyecto(), false))
                .hasSize(1);
        assertThat(buscarRequerimientos(director, cancelada.idProyecto(), true))
                .isEmpty();
    }

    @Test
    void general_conTycVigente_exigeAceptacionYLaPropagaAlMiembro() {
        PerfilCreado director = crearPerfil(
                "uc23.dir@example.com", "88823001", "Directora UC23", "modelo");
        PerfilCreado destinatario = crearPerfil(
                "uc23.dest@example.com", "88823002", "Destinataria UC23", "modelo");

        ProyectoResponse publicado = publicarProyectoConRequerimientoGral(
                director, "Desfile UC23");

        Long idTyc = jdbcTemplate.queryForObject("""
                INSERT INTO perfil_tyc (id_perfil, descripcion, fecha_inicio)
                VALUES (?, 'Términos vigentes UC-23', NOW())
                RETURNING id_tyc
                """, Long.class, destinatario.idPerfil());

        assertThatThrownBy(() -> crearInvitacionService.invitarAProyecto(
                director.idUsuario(),
                director.idPerfil(),
                publicado.idProyecto(),
                new CrearInvitacionGralRequest(destinatario.idPerfil(), "Te invito")))
                .isInstanceOf(TerminosCondicionesException.class)
                .extracting("codigo")
                .isEqualTo(TerminosCondicionesException.NO_ACEPTADOS);

        InvitacionResponse respuesta = crearInvitacionService.invitarAProyecto(
                director.idUsuario(),
                director.idPerfil(),
                publicado.idProyecto(),
                new CrearInvitacionGralRequest(
                        destinatario.idPerfil(),
                        null,
                        "Te invito",
                        new AceptacionTerminosRequest(idTyc, true)));

        assertThat(respuesta.idTycAceptado()).isEqualTo(idTyc);

        aceptarInvitacionService.aceptarGeneral(
                destinatario.idUsuario(),
                destinatario.idPerfil(),
                respuesta.idInvitacion());

        Long idTycMiembro = jdbcTemplate.queryForObject("""
                SELECT id_tyc_aceptado
                FROM miembros_proyecto
                WHERE id_proyecto = ? AND id_perfil = ?
                """, Long.class, publicado.idProyecto(), destinatario.idPerfil());

        assertThat(idTycMiembro).isEqualTo(idTyc);
    }

    private PerfilCreado crearPerfil(
            String correo,
            String dni,
            String nombreArtistico,
            String codigoProfesion) {

        RolGlobal rol = rolGlobalRepository.findByNombre("Usuario").orElseThrow();
        Genero genero = generoRepository.findByCodigo("mujer").orElseThrow();

        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .nombre("UC31").apellido("Test").dni(dni)
                .fechaNacimiento(LocalDate.now().minusYears(26))
                .correo(correo)
                .estado(org.mgroko.backend.modelo.enums.EstadoUsuario.Activo)
                .rolGlobal(rol).genero(genero).build());

        Long idProfesion = profesionRepository.findByCodigoIgnoreCase(codigoProfesion)
                .map(Profesion::getIdProfesion)
                .orElseGet(() -> profesionRepository
                        .buscar("%" + codigoProfesion + "%", codigoProfesion)
                        .get(0).getIdProfesion());

        PerfilResponse perfil = crearPerfilService.crear(usuario.getIdUsuario(),
                new CrearPerfilRequest(nombreArtistico, idProfesion,
                        "Perfil de prueba UC-31.", List.of()));

        jdbcTemplate.update(
                "INSERT INTO perfil_tyc (id_perfil, descripcion, fecha_inicio, fecha_fin) "
                        + "VALUES (?, 'TyC UC-31', NOW() - INTERVAL '1 day', NOW())",
                perfil.idPerfil());

        return new PerfilCreado(usuario.getIdUsuario(), perfil.idPerfil());
    }

    private Long idProfesion(String codigo) {
        return profesionRepository.buscar("%" + codigo + "%", codigo)
                .getFirst().getIdProfesion();
    }

    private CrearProyectoRequest proyectoConRequerimientoGral(String nombre) {
        return new CrearProyectoRequest(
                nombre, "Proyecto de prueba UC-31", Privacidad.PUBLICO,
                LocalDate.now().plusDays(30), true,
                new UbicacionRequest("0602801002"),
                null,
                List.of(new CrearRequerimientoGralRequest(
                        1, idProfesion("modelo"), "Una modelo", null, null)),
                new CrearMoodboardRequest("Telas frías, tonos neutros"));
    }

    private CrearProyectoRequest proyectoConDosRequerimientosGral(String nombre) {
        return new CrearProyectoRequest(
                nombre, "Proyecto de prueba UC-31 con dos requerimientos", Privacidad.PUBLICO,
                LocalDate.now().plusDays(30), true,
                new UbicacionRequest("0602801002"),
                null,
                List.of(
                        new CrearRequerimientoGralRequest(
                                1, idProfesion("modelo"), "Modelo A", null, null),
                        new CrearRequerimientoGralRequest(
                                1, idProfesion("modelo"), "Modelo B", null, null)),
                new CrearMoodboardRequest("Telas frías, tonos neutros"));
    }

    private CrearProyectoRequest proyectoConRequerimientoGralSinPostulacion(String nombre) {
        return new CrearProyectoRequest(
                nombre, "Proyecto de prueba UC-31 sin postulaciones", Privacidad.PUBLICO,
                LocalDate.now().plusDays(30), false,
                new UbicacionRequest("0602801002"),
                null,
                List.of(new CrearRequerimientoGralRequest(
                        1, idProfesion("modelo"), "Una modelo", null, null)),
                new CrearMoodboardRequest("Telas frías, tonos neutros"));
    }

    private CrearProyectoRequest proyectoConActividad(String nombre) {
        return new CrearProyectoRequest(
                nombre, "Proyecto de prueba UC-31 con actividad", Privacidad.PUBLICO,
                LocalDate.now().plusDays(30), false,
                new UbicacionRequest("0602801002"),
                null,
                List.of(),
                new CrearMoodboardRequest("Telas frías, tonos neutros"));
    }

    private ProyectoResponse publicarProyectoConRequerimientoGral(
            PerfilCreado director,
            String nombre) {

        ProyectoResponse borrador = crearProyectoService.crear(
                director.idUsuario(), director.idPerfil(), proyectoConRequerimientoGral(nombre));

        return publicarProyectoService.publicar(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto());
    }

    private ProyectoResponse publicarProyectoConDosRequerimientosGral(
            PerfilCreado director,
            String nombre) {

        ProyectoResponse borrador = crearProyectoService.crear(
                director.idUsuario(), director.idPerfil(),
                proyectoConDosRequerimientosGral(nombre));

        return publicarProyectoService.publicar(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto());
    }

    private ProyectoResponse publicarProyectoConRequerimientoGralSinPostulacion(
            PerfilCreado director,
            String nombre) {

        ProyectoResponse borrador = crearProyectoService.crear(
                director.idUsuario(), director.idPerfil(),
                proyectoConRequerimientoGralSinPostulacion(nombre));

        return publicarProyectoService.publicar(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto());
    }

    private ProyectoResponse publicarProyectoConRequerimientoGralYActividad(
            PerfilCreado director,
            String nombre) {

        ProyectoResponse borrador = crearProyectoService.crear(
                director.idUsuario(), director.idPerfil(), proyectoConRequerimientoGral(nombre));

        ActividadResponse actividad = crearActividadService.crear(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto(),
                new CrearActividadRequest(
                        "Actividad UC31", "Actividad con requerimiento general", 2,
                        UnidadDuracion.HORAS, null, null,
                        List.of(new CrearRequerimientoActividadRequest(
                                1, idProfesion("modelo"), "Una modelo", null, null))));

        assertThat(actividad.idActividad()).isNotNull();

        return publicarProyectoService.publicar(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto());
    }

    private ProyectoResponse publicarProyectoConActividad(
            PerfilCreado director,
            String nombre) {

        ProyectoResponse borrador = crearProyectoService.crear(
                director.idUsuario(), director.idPerfil(), proyectoConActividad(nombre));

        ActividadResponse actividad = crearActividadService.crear(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto(),
                new CrearActividadRequest(
                        "Prueba UC31", "Actividad de prueba UC-31", 2,
                        UnidadDuracion.HORAS, null, null,
                        List.of(new CrearRequerimientoActividadRequest(
                                1, idProfesion("modelo"), "Una modelo", null, null))));

        assertThat(actividad.idActividad()).isNotNull();

        return publicarProyectoService.publicar(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto());
    }

    private ProyectoResponse publicarProyectoConActividadCupo(
            PerfilCreado director,
            String nombre,
            int cantidad) {

        ProyectoResponse borrador = crearProyectoService.crear(
                director.idUsuario(), director.idPerfil(), proyectoConActividad(nombre));

        ActividadResponse actividad = crearActividadService.crear(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto(),
                new CrearActividadRequest(
                        "Actividad UC73", "Actividad UC-73 con cupo", 2,
                        UnidadDuracion.HORAS, null, null,
                        List.of(new CrearRequerimientoActividadRequest(
                                cantidad, idProfesion("modelo"), "Una modelo", null, null))));

        assertThat(actividad.idActividad()).isNotNull();

        return publicarProyectoService.publicar(
                director.idUsuario(), director.idPerfil(), borrador.idProyecto());
    }

    private void aceptarInvitacionActividad(
            PerfilCreado director,
            PerfilCreado destinatario,
            ProyectoResponse proyecto,
            Long idRequerimiento) {

        InvitacionResponse invitacion = crearInvitacionService.invitarAProyectoActividad(
                director.idUsuario(), director.idPerfil(), proyecto.idProyecto(),
                new CrearInvitacionActividadRequest(
                        idRequerimiento, destinatario.idPerfil(), null));

        aceptarInvitacionService.aceptarActividad(
                destinatario.idUsuario(), destinatario.idPerfil(),
                invitacion.idInvitacion());
    }

    private List<RequerimientoActividadBusquedaResponse> buscarRequerimientos(
            PerfilCreado director,
            Long idProyecto,
            boolean soloInvitables) {

        return buscarRequerimientoActividadService.buscar(
                director.idPerfil(), idProyecto,
                new BuscarRequerimientosActividadFiltro(
                        null, null, null, null, null, soloInvitables),
                0, 20, false).contenido();
    }

    private void cambiarEstadoActividad(Long idProyecto, String estado) {
        jdbcTemplate.update("""
                UPDATE actividad SET estado = ? WHERE id_actividad = ?
                """, estado, idActividadDe(idProyecto));
    }

    private Long requerimientoDeActividad(ProyectoResponse publicado) {
        return requerimientoActividadRepository
                .findByActividad_IdActividad(idActividadDe(publicado.idProyecto()))
                .getFirst()
                .getIdRequerimiento();
    }

    private Long idActividadDe(Long idProyecto) {
        return jdbcTemplate.queryForObject("""
                SELECT a.id_actividad FROM actividad a
                JOIN planificacion p ON p.id_planificacion = a.id_planificacion
                WHERE p.id_proyecto = ?
                """, Long.class, idProyecto);
    }
}
