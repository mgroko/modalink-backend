package org.mgroko.backend.conexiones.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mgroko.backend.conexiones.modelo.EstadoRelacionPerfil;
import org.mgroko.backend.conexiones.modelo.RelacionPerfil;
import org.mgroko.backend.modelo.Conexion;
import org.mgroko.backend.modelo.Perfil;
import org.mgroko.backend.modelo.SolicitudConexion;
import org.mgroko.backend.repositorio.ConexionRepository;
import org.mgroko.backend.repositorio.SolicitudConexionRepository;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RelacionPerfilServiceTest {

    @Mock
    private SolicitudConexionRepository solicitudConexionRepository;

    @Mock
    private ConexionRepository conexionRepository;

    @InjectMocks
    private RelacionPerfilService service;

    @Test
    void obtener_sinPerfilActivo_devuelveNinguna() {
        RelacionPerfil relacion = service.obtener(null, 20L);

        assertThat(relacion.estado()).isEqualTo(EstadoRelacionPerfil.NINGUNA);
        verifyNoInteractions(conexionRepository, solicitudConexionRepository);
    }

    @Test
    void obtener_mismoPerfil_devuelveNinguna() {
        RelacionPerfil relacion = service.obtener(10L, 10L);

        assertThat(relacion.estado()).isEqualTo(EstadoRelacionPerfil.NINGUNA);
        verifyNoInteractions(conexionRepository, solicitudConexionRepository);
    }

    @Test
    void obtener_conexionActiva_devuelveConectado() {
        Conexion conexion = Conexion.builder()
                .idConexion(5L)
                .perfil1(Perfil.builder().idPerfil(10L).build())
                .perfil2(Perfil.builder().idPerfil(20L).build())
                .build();

        when(conexionRepository.findActivaEntre(10L, 20L))
                .thenReturn(Optional.of(conexion));

        RelacionPerfil relacion = service.obtener(10L, 20L);

        assertThat(relacion.estado()).isEqualTo(EstadoRelacionPerfil.CONECTADO);
        assertThat(relacion.idConexion()).isEqualTo(5L);
    }

    @Test
    void obtener_solicitudEnviada_devuelveSolicitudEnviada() {
        SolicitudConexion solicitud = SolicitudConexion.builder()
                .idSolicitudConexion(7L)
                .perfilRemitente(Perfil.builder().idPerfil(10L).build())
                .perfilDestinatario(Perfil.builder().idPerfil(20L).build())
                .build();

        when(conexionRepository.findActivaEntre(10L, 20L))
                .thenReturn(Optional.empty());
        when(solicitudConexionRepository.findPendienteEntre(10L, 20L))
                .thenReturn(Optional.of(solicitud));

        RelacionPerfil relacion = service.obtener(10L, 20L);

        assertThat(relacion.estado()).isEqualTo(EstadoRelacionPerfil.SOLICITUD_ENVIADA);
        assertThat(relacion.idSolicitudConexion()).isEqualTo(7L);
    }

    @Test
    void obtener_solicitudRecibida_devuelveSolicitudRecibida() {
        SolicitudConexion solicitud = SolicitudConexion.builder()
                .idSolicitudConexion(7L)
                .perfilRemitente(Perfil.builder().idPerfil(20L).build())
                .perfilDestinatario(Perfil.builder().idPerfil(10L).build())
                .build();

        when(conexionRepository.findActivaEntre(10L, 20L))
                .thenReturn(Optional.empty());
        when(solicitudConexionRepository.findPendienteEntre(10L, 20L))
                .thenReturn(Optional.of(solicitud));

        RelacionPerfil relacion = service.obtener(10L, 20L);

        assertThat(relacion.estado()).isEqualTo(EstadoRelacionPerfil.SOLICITUD_RECIBIDA);
        assertThat(relacion.idSolicitudConexion()).isEqualTo(7L);
    }

    @Test
    void obtenerTodas_sinPerfilActivo_devuelveMapaVacio() {
        Map<Long, RelacionPerfil> relaciones = service.obtenerTodas(null, List.of(20L));

        assertThat(relaciones).isEmpty();
        verifyNoInteractions(conexionRepository, solicitudConexionRepository);
    }

    @Test
    void obtenerTodas_sinObjetivos_devuelveMapaVacio() {
        Map<Long, RelacionPerfil> relaciones = service.obtenerTodas(10L, List.of());

        assertThat(relaciones).isEmpty();
        verifyNoInteractions(conexionRepository, solicitudConexionRepository);
    }

    @Test
    void obtenerTodas_soloPerfilActivo_devuelveMapaVacio() {
        Map<Long, RelacionPerfil> relaciones = service.obtenerTodas(10L, List.of(10L));

        assertThat(relaciones).isEmpty();
        verifyNoInteractions(conexionRepository, solicitudConexionRepository);
    }

    @Test
    void obtenerTodas_combinaConexionesYSolicitudesPendientes() {
        when(conexionRepository.buscarIdsContrapartesActivas(10L))
                .thenReturn(List.of(20L));

        var enviada = mock(
                SolicitudConexionRepository.SolicitudPendienteContraparteProjection.class);
        when(enviada.getIdRemitente()).thenReturn(10L);
        when(enviada.getIdDestinatario()).thenReturn(30L);
        when(enviada.getIdSolicitudConexion()).thenReturn(7L);

        var recibida = mock(
                SolicitudConexionRepository.SolicitudPendienteContraparteProjection.class);
        when(recibida.getIdRemitente()).thenReturn(40L);
        when(recibida.getIdSolicitudConexion()).thenReturn(8L);

        when(solicitudConexionRepository.buscarPendientesContrapartes(10L))
                .thenReturn(List.of(enviada, recibida));

        Map<Long, RelacionPerfil> relaciones = service.obtenerTodas(
                10L, List.of(10L, 20L, 30L, 40L, 50L));

        assertThat(relaciones).hasSize(3);
        assertThat(relaciones.get(20L).estado())
                .isEqualTo(EstadoRelacionPerfil.CONECTADO);
        assertThat(relaciones.get(30L).estado())
                .isEqualTo(EstadoRelacionPerfil.SOLICITUD_ENVIADA);
        assertThat(relaciones.get(30L).idSolicitudConexion()).isEqualTo(7L);
        assertThat(relaciones.get(40L).estado())
                .isEqualTo(EstadoRelacionPerfil.SOLICITUD_RECIBIDA);
        assertThat(relaciones.get(40L).idSolicitudConexion()).isEqualTo(8L);
        assertThat(relaciones).doesNotContainKey(10L);
        assertThat(relaciones).doesNotContainKey(50L);
    }
}
