package org.mgroko.backend.perfiles.servicio;

import java.util.List;
import java.util.Map;

import org.mgroko.backend.common.dto.PaginaResponse;
import org.mgroko.backend.conexiones.modelo.RelacionPerfil;
import org.mgroko.backend.conexiones.servicio.RelacionPerfilService;
import org.mgroko.backend.modelo.Perfil;
import org.mgroko.backend.perfiles.dto.BuscarPerfilesFiltro;
import org.mgroko.backend.perfiles.dto.PerfilBusquedaResponse;
import org.mgroko.backend.perfiles.especificacion.PerfilSpecifications;
import org.mgroko.backend.perfiles.mapper.PerfilMapper;
import org.mgroko.backend.presencia.servicio.PresenciaService;
import org.mgroko.backend.repositorio.PerfilRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuscarPerfilService {

    private final PerfilRepository perfilRepository;
    private final PresenciaService presenciaService;
    private final RelacionPerfilService relacionPerfilService;

    public BuscarPerfilService(
            PerfilRepository perfilRepository,
            PresenciaService presenciaService,
            RelacionPerfilService relacionPerfilService) {
        this.perfilRepository = perfilRepository;
        this.presenciaService = presenciaService;
        this.relacionPerfilService = relacionPerfilService;
    }

    @Transactional(readOnly = true)
    public PaginaResponse<PerfilBusquedaResponse> buscarPerfiles(
            BuscarPerfilesFiltro filtro,
            int page,
            int size,
            boolean todos) {
        return buscarPerfiles(filtro, page, size, todos, null);
    }

    @Transactional(readOnly = true)
    public PaginaResponse<PerfilBusquedaResponse> buscarPerfiles(
            BuscarPerfilesFiltro filtro,
            int page,
            int size,
            boolean todos,
            Long idPerfilActivo) {

        Pageable pageable;
        Sort sort = Sort.by(Sort.Direction.ASC, "nombreArtistico");

        if (todos || size <= 0) {
            // Se devuelven todos los resultados
            pageable = Pageable.unpaged(sort);
        } else {
            int paginaAjustada = Math.max(0, page);
            pageable = PageRequest.of(paginaAjustada, size, sort);
        }

        Specification<Perfil> spec = PerfilSpecifications.conFiltros(filtro);
        Page<Perfil> resultados = perfilRepository.findAll(spec, pageable);

        var ahora = presenciaService.ahora();
        List<Long> idsPerfil = resultados.stream()
                .map(Perfil::getIdPerfil)
                .toList();
        Map<Long, RelacionPerfil> relaciones = relacionPerfilService
                .obtenerTodas(idPerfilActivo, idsPerfil);

        Page<PerfilBusquedaResponse> paginaDto = resultados.map(perfil ->
                PerfilMapper.toBusquedaResponse(
                        perfil,
                        presenciaService.estaEnLinea(perfil, ahora),
                        relaciones.get(perfil.getIdPerfil())));
        return PaginaResponse.fromPage(paginaDto);
    }
}
