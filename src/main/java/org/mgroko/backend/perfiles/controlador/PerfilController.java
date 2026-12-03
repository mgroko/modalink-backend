package org.mgroko.backend.perfiles.controlador;

import java.util.List;

import org.mgroko.backend.perfiles.dto.CrearPerfilRequest;
import org.mgroko.backend.perfiles.dto.EditarPerfilRequest;
import org.mgroko.backend.perfiles.dto.EliminarPerfilResponse;
import org.mgroko.backend.perfiles.dto.PerfilResponse;
import org.mgroko.backend.perfiles.servicio.ActivarPerfilService;
import org.mgroko.backend.perfiles.servicio.CrearPerfilService;
import org.mgroko.backend.perfiles.servicio.EditarPerfilService;
import org.mgroko.backend.perfiles.servicio.EliminarPerfilService;
import org.mgroko.backend.perfiles.servicio.FotoPerfilService;
import org.mgroko.backend.perfiles.servicio.ReactivarPerfilService;
import org.mgroko.backend.perfiles.servicio.UsuarioPerfilService;
import org.mgroko.backend.perfiles.exception.PerfilActivoNoSeleccionadoException;
import org.mgroko.backend.security.ContextoAutenticacion;
import org.mgroko.backend.security.JwtCookieFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@PreAuthorize("hasRole('USUARIO')")
public class PerfilController {

    private final CrearPerfilService crearPerfilService;
    private final UsuarioPerfilService usuarioPerfilService;
    private final EditarPerfilService editarPerfilService;
    private final EliminarPerfilService eliminarPerfilService;
    private final ReactivarPerfilService reactivarPerfilService;
    private final ActivarPerfilService activarPerfilService;
    private final FotoPerfilService fotoPerfilService;
    private final JwtCookieFactory jwtCookieFactory;
    private final org.mgroko.backend.perfiles.servicio.BuscarPerfilService buscarPerfilService;
    private final org.mgroko.backend.perfiles.servicio.VerPerfilService verPerfilService;

    public PerfilController(CrearPerfilService crearPerfilService,
            UsuarioPerfilService usuarioPerfilService,
            EditarPerfilService editarPerfilService,
            EliminarPerfilService eliminarPerfilService,
            ReactivarPerfilService reactivarPerfilService,
            ActivarPerfilService activarPerfilService,
            FotoPerfilService fotoPerfilService,
            JwtCookieFactory jwtCookieFactory,
            org.mgroko.backend.perfiles.servicio.BuscarPerfilService buscarPerfilService,
            org.mgroko.backend.perfiles.servicio.VerPerfilService verPerfilService) {
        this.crearPerfilService = crearPerfilService;
        this.usuarioPerfilService = usuarioPerfilService;
        this.editarPerfilService = editarPerfilService;
        this.eliminarPerfilService = eliminarPerfilService;
        this.reactivarPerfilService = reactivarPerfilService;
        this.activarPerfilService = activarPerfilService;
        this.fotoPerfilService = fotoPerfilService;
        this.jwtCookieFactory = jwtCookieFactory;
        this.buscarPerfilService = buscarPerfilService;
        this.verPerfilService = verPerfilService;
    }

    // UC-16 - Buscar perfiles registrados con criterios de filtrado y paginación parametrizable
    @GetMapping("/perfiles/buscar")
    public ResponseEntity<org.mgroko.backend.common.dto.PaginaResponse<org.mgroko.backend.perfiles.dto.PerfilBusquedaResponse>> buscar(
            @org.springframework.web.bind.annotation.ModelAttribute org.mgroko.backend.perfiles.dto.BuscarPerfilesFiltro filtro,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") int page,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") int size,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean todos,
            Authentication authentication) {
        Long idPerfilActivo = null;
        if (authentication.getDetails() instanceof ContextoAutenticacion contexto) {
            idPerfilActivo = contexto.idPerfilActivo();
        }
        var response = buscarPerfilService.buscarPerfiles(
                filtro, page, size, todos, idPerfilActivo);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/perfiles")
    public ResponseEntity<PerfilResponse> crear(
            @Valid @RequestBody CrearPerfilRequest request,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        PerfilResponse response = crearPerfilService.crear(idUsuario, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/usuarios/me/perfiles")
    public ResponseEntity<List<PerfilResponse>> listarPerfilesPropios(Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        List<PerfilResponse> response = usuarioPerfilService.listarPerfilesPropios(idUsuario);
        return ResponseEntity.ok(response);
    }

    // UC-14 - Ver perfil completo (propio o de terceros activos) / UC-11 Paso 2
    @GetMapping("/perfiles/{idPerfil}")
    public ResponseEntity<org.mgroko.backend.perfiles.dto.PerfilDetalleResponse> obtener(
            @PathVariable Long idPerfil,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        Long idPerfilActivo = null;
        if (authentication.getDetails() instanceof org.mgroko.backend.security.ContextoAutenticacion contexto) {
            idPerfilActivo = contexto.idPerfilActivo();
        }
        org.mgroko.backend.perfiles.dto.PerfilDetalleResponse response =
                verPerfilService.obtenerDetalle(idPerfil, idUsuario, idPerfilActivo);
        return ResponseEntity.ok(response);
    }

    // UC-11 - Editar perfil
    @PutMapping("/perfiles/{idPerfil}")
    public ResponseEntity<PerfilResponse> editar(
            @PathVariable Long idPerfil,
            @Valid @RequestBody EditarPerfilRequest request,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        PerfilResponse response = editarPerfilService.editar(idUsuario, idPerfil, request);
        return ResponseEntity.ok(response);
    }

    // UC-12 - Solicitar baja del perfil (cuenta regresiva de 30 días)
    @DeleteMapping("/perfiles/{idPerfil}")
    public ResponseEntity<EliminarPerfilResponse> eliminar(
            @PathVariable Long idPerfil,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        EliminarPerfilResponse response = eliminarPerfilService.eliminar(idUsuario, idPerfil);
        return ResponseEntity.ok(response);
    }

// UC-12 - Reactivar el perfil dentro de los 30 días
    @PostMapping("/perfiles/{idPerfil}/reactivar")
    public ResponseEntity<PerfilResponse> reactivar(
            @PathVariable Long idPerfil,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        PerfilResponse response = reactivarPerfilService.reactivar(idUsuario, idPerfil);
        return ResponseEntity.ok(response);
    }

// UC-13 - Cambiar perfil activo (sirve tanto para la primera selección como para alternar entre perfiles)
    @PatchMapping("/perfiles/{idPerfil}/activar")
    public ResponseEntity<PerfilResponse> activar(
            @PathVariable Long idPerfil,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        ActivarPerfilService.ActivarPerfilResultado resultado = activarPerfilService.activar(idUsuario, idPerfil);

        ResponseCookie cookie = jwtCookieFactory.crear(resultado.token());

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(resultado.perfil());
    }

    // Obtener perfil actualmente activo en la sesión
    @GetMapping("/perfiles/activo")
    public ResponseEntity<PerfilResponse> obtenerPerfilActivo(Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());

        Long idPerfilActivo = null;
        if (authentication.getDetails() instanceof ContextoAutenticacion contexto) {
            idPerfilActivo = contexto.idPerfilActivo();
        }

        if (idPerfilActivo == null) {
            throw new PerfilActivoNoSeleccionadoException();
        }

        PerfilResponse response = usuarioPerfilService.obtenerPerfilPropio(idUsuario, idPerfilActivo);
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/perfiles/{idPerfil}/foto", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PerfilResponse> subirFoto(
            @PathVariable Long idPerfil,
            @org.springframework.web.bind.annotation.RequestParam("archivo") org.springframework.web.multipart.MultipartFile archivo,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        PerfilResponse response = fotoPerfilService.subirFoto(idUsuario, idPerfil, archivo);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/perfiles/{idPerfil}/foto")
    public ResponseEntity<PerfilResponse> eliminarFoto(
            @PathVariable Long idPerfil,
            Authentication authentication) {
        Long idUsuario = Long.parseLong((String) authentication.getPrincipal());
        PerfilResponse response = fotoPerfilService.eliminarFoto(idUsuario, idPerfil);
        return ResponseEntity.ok(response);
    }

}