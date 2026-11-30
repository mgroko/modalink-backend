package org.mgroko.backend.repositorio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class AuditoriaPublicacionColaboracionIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final AtomicInteger SECUENCIA = new AtomicInteger();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void altaYEliminacionDePublicacionRegistranOperadorYDetalle() {
        long idUsuario = insertarUsuario();
        long idPerfil = insertarPerfil(idUsuario);
        setOperador(idUsuario);

        long idPublicacion = insertarPublicacion(idPerfil, "Editorial auditada");

        Map<String, Object> alta = buscarAuditoria(
                "publicacion", idPublicacion, "PUBLICACION_CREADA");
        assertThat(((Number) alta.get("id_usuario")).longValue()).isEqualTo(idUsuario);
        assertDetalle(((Number) alta.get("id_auditoria")).longValue(),
                "titulo", null, "Editorial auditada");

        jdbcTemplate.update(
                "DELETE FROM publicacion WHERE id_publicacion = ?", idPublicacion);

        Map<String, Object> baja = buscarAuditoria(
                "publicacion", idPublicacion, "PUBLICACION_ELIMINADA");
        assertThat(((Number) baja.get("id_usuario")).longValue()).isEqualTo(idUsuario);
        assertDetalle(((Number) baja.get("id_auditoria")).longValue(),
                "registro", "EXISTENTE", "ELIMINADO");
    }

    @Test
    void cambiosDeColaboracionManualYSolicitudRegistranSuOrigen() {
        long idUsuarioA = insertarUsuario();
        long idUsuarioB = insertarUsuario();
        long idPerfilA = insertarPerfil(idUsuarioA);
        long idPerfilB = insertarPerfil(idUsuarioB);
        long idPublicacion = insertarPublicacion(idPerfilA, "Colaboración manual");
        setOperador(idUsuarioA);

        jdbcTemplate.update("""
                INSERT INTO solicitud_colaboracion (
                    estado, id_publicacion, id_perfil_remitente, id_perfil_destinatario)
                VALUES ('PENDIENTE', ?, ?, ?)
                """, idPublicacion, idPerfilA, idPerfilB);
        long idSolicitud = jdbcTemplate.queryForObject("""
                SELECT id_solicitud_colaboracion
                FROM solicitud_colaboracion
                WHERE id_publicacion = ? AND id_perfil_destinatario = ?
                """, Long.class, idPublicacion, idPerfilB);

        jdbcTemplate.update("""
                UPDATE solicitud_colaboracion
                SET estado = 'ACEPTADA', fecha_respuesta = CURRENT_TIMESTAMP
                WHERE id_solicitud_colaboracion = ?
                """, idSolicitud);

        jdbcTemplate.update("""
                INSERT INTO colaborador_publicacion (id_publicacion, id_perfil)
                VALUES (?, ?)
                """, idPublicacion, idPerfilB);
        jdbcTemplate.update("""
                INSERT INTO colaborador_publicacion_origen (id_publicacion, id_perfil, origen)
                VALUES (?, ?, 'MANUAL')
                """, idPublicacion, idPerfilB);

        Map<String, Object> agregado = buscarAuditoria(
                "publicacion", idPublicacion, "COLABORADOR_AGREGADO");
        assertThat(((Number) agregado.get("id_usuario")).longValue()).isEqualTo(idUsuarioA);
        assertDetalle(((Number) agregado.get("id_auditoria")).longValue(),
                "origen", null, "MANUAL");

        jdbcTemplate.update("""
                UPDATE colaborador_publicacion_origen
                SET origen = 'AMBOS'
                WHERE id_publicacion = ? AND id_perfil = ?
                """, idPublicacion, idPerfilB);
        Map<String, Object> cambioOrigen = buscarAuditoria(
                "publicacion", idPublicacion, "COLABORACION_ORIGEN_CAMBIADO");
        assertDetalle(((Number) cambioOrigen.get("id_auditoria")).longValue(),
                "origen", "MANUAL", "AMBOS");

        jdbcTemplate.update("""
                DELETE FROM colaborador_publicacion_origen
                WHERE id_publicacion = ? AND id_perfil = ?
                """, idPublicacion, idPerfilB);
        Map<String, Object> quitado = buscarAuditoria(
                "publicacion", idPublicacion, "COLABORADOR_QUITADO");
        assertDetalle(((Number) quitado.get("id_auditoria")).longValue(),
                "origen", "AMBOS", null);

        assertThat(contarAuditorias(
                "solicitud_colaboracion", idSolicitud, "SOLICITUD_COLABORACION_CREADA"))
                .isEqualTo(1);
        assertThat(contarAuditorias(
                "solicitud_colaboracion", idSolicitud, "SOLICITUD_COLABORACION_ACEPTADA"))
                .isEqualTo(1);

        jdbcTemplate.update("""
                INSERT INTO solicitud_colaboracion (
                    estado, id_publicacion, id_perfil_remitente, id_perfil_destinatario)
                VALUES ('PENDIENTE', ?, ?, ?)
                """, idPublicacion, idPerfilA, idPerfilB);
        long idSolicitudRechazada = jdbcTemplate.queryForObject("""
                SELECT id_solicitud_colaboracion
                FROM solicitud_colaboracion
                WHERE id_publicacion = ? AND id_perfil_destinatario = ?
                  AND estado = 'PENDIENTE'
                """, Long.class, idPublicacion, idPerfilB);
        jdbcTemplate.update("""
                UPDATE solicitud_colaboracion
                SET estado = 'RECHAZADA', fecha_respuesta = CURRENT_TIMESTAMP
                WHERE id_solicitud_colaboracion = ?
                """, idSolicitudRechazada);
        assertThat(contarAuditorias(
                "solicitud_colaboracion",
                idSolicitudRechazada,
                "SOLICITUD_COLABORACION_RECHAZADA")).isEqualTo(1);

        jdbcTemplate.update("""
                INSERT INTO solicitud_colaboracion (
                    estado, id_publicacion, id_perfil_remitente, id_perfil_destinatario)
                VALUES ('PENDIENTE', ?, ?, ?)
                """, idPublicacion, idPerfilA, idPerfilB);
        long idSolicitudPendiente = jdbcTemplate.queryForObject("""
                SELECT id_solicitud_colaboracion
                FROM solicitud_colaboracion
                WHERE id_publicacion = ? AND id_perfil_destinatario = ?
                  AND estado = 'PENDIENTE'
                """, Long.class, idPublicacion, idPerfilB);
        jdbcTemplate.update(
                "DELETE FROM solicitud_colaboracion WHERE id_solicitud_colaboracion = ?",
                idSolicitudPendiente);
        assertThat(contarAuditorias(
                "solicitud_colaboracion",
                idSolicitudPendiente,
                "SOLICITUD_COLABORACION_ELIMINADA")).isEqualTo(1);
    }

    @Test
    void colaboracionAutomaticaRegistraDeteccionRespuestasEstadoYEliminacionDePublicacion() {
        long idUsuarioA = insertarUsuario();
        long idUsuarioB = insertarUsuario();
        long idPerfilA = insertarPerfil(idUsuarioA);
        long idPerfilB = insertarPerfil(idUsuarioB);
        long idPublicacionA = insertarPublicacion(idPerfilA, "Publicación A");
        long idPublicacionB = insertarPublicacion(idPerfilB, "Publicación B");

        limpiarOperador();
        long idColaboracion = insertarColaboracionAutomatica(
                idPublicacionA, idPublicacionB, idPerfilA, idPerfilB);

        Map<String, Object> detectada = buscarAuditoria(
                "colaboracion_automatica",
                idColaboracion,
                "COLABORACION_AUTOMATICA_DETECTADA");
        assertThat(detectada.get("id_usuario")).isNull();

        setOperador(idUsuarioB);
        jdbcTemplate.update("""
                UPDATE colaboracion_automatica
                SET estado_perfil_a = 'CONFIRMADA',
                    fecha_respuesta_a = CURRENT_TIMESTAMP
                WHERE id_colaboracion_automatica = ?
                """, idColaboracion);
        assertThat(contarAuditorias(
                "colaboracion_automatica",
                idColaboracion,
                "COLABORACION_AUTOMATICA_RESPONDIDA")).isEqualTo(1);

        jdbcTemplate.update("""
                UPDATE colaboracion_automatica
                SET estado = 'CONFIRMADA',
                    estado_perfil_b = 'CONFIRMADA',
                    fecha_respuesta_b = CURRENT_TIMESTAMP,
                    fecha_confirmacion = CURRENT_TIMESTAMP
                WHERE id_colaboracion_automatica = ?
                """, idColaboracion);
        assertThat(contarAuditorias(
                "colaboracion_automatica",
                idColaboracion,
                "COLABORACION_AUTOMATICA_CONFIRMADA")).isEqualTo(1);

        jdbcTemplate.update(
                "DELETE FROM publicacion WHERE id_publicacion = ?", idPublicacionA);
        Map<String, Object> publicacionEliminada = buscarAuditoria(
                "colaboracion_automatica",
                idColaboracion,
                "COLABORACION_AUTOMATICA_PUBLICACION_ELIMINADA");
        assertDetalle(((Number) publicacionEliminada.get("id_auditoria")).longValue(),
                "idPublicacionA", String.valueOf(idPublicacionA), null);

        jdbcTemplate.update("""
                DELETE FROM colaboracion_automatica
                WHERE id_colaboracion_automatica = ?
                """, idColaboracion);
        assertThat(contarAuditorias(
                "colaboracion_automatica",
                idColaboracion,
                "COLABORACION_AUTOMATICA_ELIMINADA")).isEqualTo(1);
    }

    @Test
    void estadosTerminalesDeColaboracionAutomaticaSeDistinguen() {
        long idUsuarioA = insertarUsuario();
        long idUsuarioB = insertarUsuario();
        long idPerfilA = insertarPerfil(idUsuarioA);
        long idPerfilB = insertarPerfil(idUsuarioB);
        long idPublicacionA = insertarPublicacion(idPerfilA, "Publicación estados A");
        long idPublicacionB = insertarPublicacion(idPerfilB, "Publicación estados B");

        long idRechazada = insertarColaboracionAutomatica(
                idPublicacionA, idPublicacionB, idPerfilA, idPerfilB);
        jdbcTemplate.update("""
                UPDATE colaboracion_automatica
                SET estado = 'RECHAZADA'
                WHERE id_colaboracion_automatica = ?
                """, idRechazada);
        assertThat(contarAuditorias(
                "colaboracion_automatica",
                idRechazada,
                "COLABORACION_AUTOMATICA_RECHAZADA")).isEqualTo(1);

        long idCancelada = insertarColaboracionAutomatica(
                idPublicacionA, idPublicacionB, idPerfilA, idPerfilB);
        jdbcTemplate.update("""
                UPDATE colaboracion_automatica
                SET estado = 'CANCELADA'
                WHERE id_colaboracion_automatica = ?
                """, idCancelada);
        assertThat(contarAuditorias(
                "colaboracion_automatica",
                idCancelada,
                "COLABORACION_AUTOMATICA_CANCELADA")).isEqualTo(1);

        long idDisuelta = insertarColaboracionAutomatica(
                idPublicacionA, idPublicacionB, idPerfilA, idPerfilB);
        jdbcTemplate.update("""
                UPDATE colaboracion_automatica
                SET estado = 'CONFIRMADA'
                WHERE id_colaboracion_automatica = ?
                """, idDisuelta);
        jdbcTemplate.update("""
                UPDATE colaboracion_automatica
                SET estado = 'DISUELTA'
                WHERE id_colaboracion_automatica = ?
                """, idDisuelta);
        assertThat(contarAuditorias(
                "colaboracion_automatica",
                idDisuelta,
                "COLABORACION_AUTOMATICA_DISUELTA")).isEqualTo(1);
    }

    private long insertarUsuario() {
        int n = SECUENCIA.incrementAndGet();
        return jdbcTemplate.queryForObject("""
                INSERT INTO usuario (
                    nombre, apellido, dni, fecha_nacimiento, correo, estado,
                    id_genero, id_rol_global)
                VALUES (?, ?, ?, DATE '1990-01-01', ?, 'ACTIVO',
                        (SELECT id_genero FROM genero ORDER BY id_genero LIMIT 1),
                        (SELECT id_rol_global FROM rol_global WHERE codigo = 'USUARIO'))
                RETURNING id_usuario
                """, Long.class,
                "Audit" + n,
                "Publicacion",
                String.format("%08d", n),
                "audit-publicacion-" + n + "@test.com");
    }

    private long insertarPerfil(long idUsuario) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO perfil (
                    id_usuario, estado, nombre_artistico, biografia, id_profesion)
                VALUES (?, 'ACTIVO', ?, 'Perfil de auditoría',
                        (SELECT id_profesion FROM profesion ORDER BY id_profesion LIMIT 1))
                RETURNING id_perfil
                """, Long.class, idUsuario, "Perfil " + SECUENCIA.incrementAndGet());
    }

    private long insertarPublicacion(long idPerfil, String titulo) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO publicacion (titulo, descripcion, id_perfil)
                VALUES (?, 'Publicación de prueba', ?)
                RETURNING id_publicacion
                """, Long.class, titulo, idPerfil);
    }

    private long insertarColaboracionAutomatica(
            long idPublicacionA,
            long idPublicacionB,
            long idPerfilA,
            long idPerfilB) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO colaboracion_automatica (
                    id_publicacion_a, id_publicacion_b, id_perfil_a, id_perfil_b)
                VALUES (?, ?, ?, ?)
                RETURNING id_colaboracion_automatica
                """, Long.class, idPublicacionA, idPublicacionB, idPerfilA, idPerfilB);
    }

    private void setOperador(long idUsuario) {
        jdbcTemplate.queryForObject(
                "SELECT set_config('app.id_usuario', ?, true)",
                String.class,
                String.valueOf(idUsuario));
    }

    private void limpiarOperador() {
        jdbcTemplate.queryForObject(
                "SELECT set_config('app.id_usuario', '', true)",
                String.class);
    }

    private Map<String, Object> buscarAuditoria(
            String entidad,
            long idAfectado,
            String tipoEvento) {
        return jdbcTemplate.queryForMap("""
                SELECT id_auditoria, id_usuario
                FROM auditoria
                WHERE entidad_afectada = ?
                  AND id_afectado = ?
                  AND tipo_evento = ?
                ORDER BY id_auditoria DESC
                LIMIT 1
                """, entidad, idAfectado, tipoEvento);
    }

    private long contarAuditorias(String entidad, long idAfectado, String tipoEvento) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM auditoria
                WHERE entidad_afectada = ?
                  AND id_afectado = ?
                  AND tipo_evento = ?
                """, Long.class, entidad, idAfectado, tipoEvento);
    }

    private void assertDetalle(
            long idAuditoria,
            String campo,
            String anterior,
            String nuevo) {
        Map<String, Object> detalle = jdbcTemplate.queryForMap("""
                SELECT valor_anterior, valor_nuevo
                FROM detalle_auditoria
                WHERE id_auditoria = ? AND campo = ?
                """, idAuditoria, campo);
        assertThat(detalle.get("valor_anterior")).isEqualTo(anterior);
        assertThat(detalle.get("valor_nuevo")).isEqualTo(nuevo);
    }
}
