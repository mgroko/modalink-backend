-- UC-70 - Auditoria de publicaciones y colaboraciones.
-- Idempotente: se puede aplicar sobre una base existente más de una vez.

BEGIN;

INSERT INTO tipo_evento_auditoria (codigo, nombre, descripcion, modulo) VALUES
    ('PUBLICACION_CREADA', 'Alta de publicación', 'Creación de una publicación', 'PUBLICACIONES'),
    ('PUBLICACION_ELIMINADA', 'Eliminación de publicación', 'Eliminación física de una publicación', 'PUBLICACIONES'),
    ('PUBLICACION_OCULTADA', 'Ocultamiento de publicación', 'Publicación ocultada por moderación administrativa', 'PUBLICACIONES'),
    ('PUBLICACION_REACTIVADA', 'Reactivación de publicación', 'Publicación reactivada por moderación administrativa', 'PUBLICACIONES'),
    ('COLABORADOR_AGREGADO', 'Colaborador agregado', 'Alta de una etiqueta de colaborador', 'COLABORACIONES'),
    ('COLABORADOR_QUITADO', 'Colaborador quitado', 'Baja de una etiqueta de colaborador', 'COLABORACIONES'),
    ('COLABORACION_ORIGEN_CAMBIADO', 'Origen de colaboración cambiado', 'Cambio entre origen manual, automático o ambos', 'COLABORACIONES'),
    ('SOLICITUD_COLABORACION_CREADA', 'Solicitud de colaboración creada', 'Envío de una solicitud de colaboración', 'COLABORACIONES'),
    ('SOLICITUD_COLABORACION_ACEPTADA', 'Solicitud de colaboración aceptada', 'Aceptación de una solicitud de colaboración', 'COLABORACIONES'),
    ('SOLICITUD_COLABORACION_RECHAZADA', 'Solicitud de colaboración rechazada', 'Rechazo de una solicitud de colaboración', 'COLABORACIONES'),
    ('SOLICITUD_COLABORACION_ELIMINADA', 'Solicitud de colaboración eliminada', 'Eliminación de una solicitud de colaboración', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_DETECTADA', 'Colaboración automática detectada', 'Detección de una posible colaboración', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_RESPONDIDA', 'Colaboración automática respondida', 'Respuesta individual a una colaboración automática pendiente', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_CONFIRMADA', 'Colaboración automática confirmada', 'Confirmación de ambos perfiles', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_RECHAZADA', 'Colaboración automática rechazada', 'Rechazo de una colaboración automática', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_CANCELADA', 'Colaboración automática cancelada', 'Cancelación de una propuesta automática pendiente', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_DISUELTA', 'Colaboración automática disuelta', 'Disolución de una colaboración automática confirmada', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_PUBLICACION_ELIMINADA', 'Publicación de colaboración eliminada', 'Eliminación de una publicación vinculada a una colaboración automática', 'COLABORACIONES'),
    ('COLABORACION_AUTOMATICA_ELIMINADA', 'Colaboración automática eliminada', 'Eliminación física de una colaboración automática', 'COLABORACIONES')
ON CONFLICT (codigo) DO UPDATE
    SET nombre = EXCLUDED.nombre,
        descripcion = EXCLUDED.descripcion,
        modulo = EXCLUDED.modulo,
        activo = true;

CREATE OR REPLACE FUNCTION fn_auditar_ciclo_publicacion() RETURNS trigger AS $$
DECLARE
    v_detalle jsonb;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'titulo', 'nuevo', NEW.titulo),
            jsonb_build_object('campo', 'estado', 'nuevo', NEW.estado),
            jsonb_build_object('campo', 'idPerfil', 'nuevo', NEW.id_perfil::text),
            jsonb_build_object('campo', 'idProyecto', 'nuevo', NEW.id_proyecto::text)
        );
        PERFORM fn_auditoria_registrar(
            'publicacion', NEW.id_publicacion, 'PUBLICACION_CREADA', 'INSERT', v_detalle);
        RETURN NEW;
    END IF;

    v_detalle := jsonb_build_array(
        jsonb_build_object('campo', 'titulo', 'anterior', OLD.titulo),
        jsonb_build_object('campo', 'estado', 'anterior', OLD.estado),
        jsonb_build_object('campo', 'idPerfil', 'anterior', OLD.id_perfil::text),
        jsonb_build_object('campo', 'idProyecto', 'anterior', OLD.id_proyecto::text),
        jsonb_build_object('campo', 'registro', 'anterior', 'EXISTENTE', 'nuevo', 'ELIMINADO')
    );
    PERFORM fn_auditoria_registrar(
        'publicacion', OLD.id_publicacion, 'PUBLICACION_ELIMINADA', 'DELETE', v_detalle);
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_auditar_ciclo_publicacion ON publicacion;
CREATE TRIGGER trg_auditar_ciclo_publicacion
    AFTER INSERT OR DELETE ON publicacion
    FOR EACH ROW EXECUTE FUNCTION fn_auditar_ciclo_publicacion();

CREATE OR REPLACE FUNCTION fn_auditar_origen_colaborador_publicacion() RETURNS trigger AS $$
DECLARE
    v_detalle jsonb;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'idPerfil', 'nuevo', NEW.id_perfil::text),
            jsonb_build_object('campo', 'origen', 'nuevo', NEW.origen),
            jsonb_build_object(
                'campo', 'idColaboracionAutomatica',
                'nuevo', NEW.id_colaboracion_automatica::text)
        );
        PERFORM fn_auditoria_registrar(
            'publicacion', NEW.id_publicacion, 'COLABORADOR_AGREGADO', 'INSERT', v_detalle);
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF OLD.origen IS DISTINCT FROM NEW.origen
                OR OLD.id_colaboracion_automatica IS DISTINCT FROM NEW.id_colaboracion_automatica THEN
            v_detalle := jsonb_build_array(
                jsonb_build_object('campo', 'idPerfil', 'nuevo', NEW.id_perfil::text),
                jsonb_build_object('campo', 'origen', 'anterior', OLD.origen, 'nuevo', NEW.origen),
                jsonb_build_object(
                    'campo', 'idColaboracionAutomatica',
                    'anterior', OLD.id_colaboracion_automatica::text,
                    'nuevo', NEW.id_colaboracion_automatica::text)
            );
            PERFORM fn_auditoria_registrar(
                'publicacion',
                NEW.id_publicacion,
                'COLABORACION_ORIGEN_CAMBIADO',
                'UPDATE',
                v_detalle);
        END IF;
        RETURN NEW;
    END IF;

    v_detalle := jsonb_build_array(
        jsonb_build_object('campo', 'idPerfil', 'anterior', OLD.id_perfil::text),
        jsonb_build_object('campo', 'origen', 'anterior', OLD.origen),
        jsonb_build_object(
            'campo', 'idColaboracionAutomatica',
            'anterior', OLD.id_colaboracion_automatica::text)
    );
    PERFORM fn_auditoria_registrar(
        'publicacion', OLD.id_publicacion, 'COLABORADOR_QUITADO', 'DELETE', v_detalle);
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_auditar_origen_colaborador_publicacion
    ON colaborador_publicacion_origen;
CREATE TRIGGER trg_auditar_origen_colaborador_publicacion
    AFTER INSERT OR UPDATE OR DELETE ON colaborador_publicacion_origen
    FOR EACH ROW EXECUTE FUNCTION fn_auditar_origen_colaborador_publicacion();

CREATE OR REPLACE FUNCTION fn_auditar_solicitud_colaboracion() RETURNS trigger AS $$
DECLARE
    v_detalle jsonb;
    v_evento varchar(60);
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'idPublicacion', 'nuevo', NEW.id_publicacion::text),
            jsonb_build_object('campo', 'idPerfilRemitente', 'nuevo', NEW.id_perfil_remitente::text),
            jsonb_build_object('campo', 'idPerfilDestinatario', 'nuevo', NEW.id_perfil_destinatario::text),
            jsonb_build_object('campo', 'estado', 'nuevo', NEW.estado)
        );
        PERFORM fn_auditoria_registrar(
            'solicitud_colaboracion',
            NEW.id_solicitud_colaboracion,
            'SOLICITUD_COLABORACION_CREADA',
            'INSERT',
            v_detalle);
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF OLD.estado IS DISTINCT FROM NEW.estado THEN
            v_evento := CASE NEW.estado
                WHEN 'ACEPTADA' THEN 'SOLICITUD_COLABORACION_ACEPTADA'
                WHEN 'RECHAZADA' THEN 'SOLICITUD_COLABORACION_RECHAZADA'
                ELSE NULL
            END;
            IF v_evento IS NOT NULL THEN
                v_detalle := jsonb_build_array(
                    jsonb_build_object('campo', 'estado', 'anterior', OLD.estado, 'nuevo', NEW.estado),
                    jsonb_build_object('campo', 'idPublicacion', 'nuevo', NEW.id_publicacion::text),
                    jsonb_build_object('campo', 'idPerfilRemitente', 'nuevo', NEW.id_perfil_remitente::text),
                    jsonb_build_object('campo', 'idPerfilDestinatario', 'nuevo', NEW.id_perfil_destinatario::text)
                );
                PERFORM fn_auditoria_registrar(
                    'solicitud_colaboracion',
                    NEW.id_solicitud_colaboracion,
                    v_evento,
                    'UPDATE',
                    v_detalle);
            END IF;
        END IF;
        RETURN NEW;
    END IF;

    v_detalle := jsonb_build_array(
        jsonb_build_object('campo', 'idPublicacion', 'anterior', OLD.id_publicacion::text),
        jsonb_build_object('campo', 'idPerfilRemitente', 'anterior', OLD.id_perfil_remitente::text),
        jsonb_build_object('campo', 'idPerfilDestinatario', 'anterior', OLD.id_perfil_destinatario::text),
        jsonb_build_object('campo', 'estado', 'anterior', OLD.estado)
    );
    PERFORM fn_auditoria_registrar(
        'solicitud_colaboracion',
        OLD.id_solicitud_colaboracion,
        'SOLICITUD_COLABORACION_ELIMINADA',
        'DELETE',
        v_detalle);
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_auditar_solicitud_colaboracion ON solicitud_colaboracion;
CREATE TRIGGER trg_auditar_solicitud_colaboracion
    AFTER INSERT OR UPDATE OR DELETE ON solicitud_colaboracion
    FOR EACH ROW EXECUTE FUNCTION fn_auditar_solicitud_colaboracion();

CREATE OR REPLACE FUNCTION fn_auditar_colaboracion_automatica() RETURNS trigger AS $$
DECLARE
    v_detalle jsonb;
    v_evento varchar(60);
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'idPublicacionA', 'nuevo', NEW.id_publicacion_a::text),
            jsonb_build_object('campo', 'idPublicacionB', 'nuevo', NEW.id_publicacion_b::text),
            jsonb_build_object('campo', 'idPerfilA', 'nuevo', NEW.id_perfil_a::text),
            jsonb_build_object('campo', 'idPerfilB', 'nuevo', NEW.id_perfil_b::text),
            jsonb_build_object('campo', 'tipoCoincidencia', 'nuevo', NEW.tipo_coincidencia),
            jsonb_build_object('campo', 'estado', 'nuevo', NEW.estado)
        );
        PERFORM fn_auditoria_registrar(
            'colaboracion_automatica',
            NEW.id_colaboracion_automatica,
            'COLABORACION_AUTOMATICA_DETECTADA',
            'INSERT',
            v_detalle);
        RETURN NEW;
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'idPublicacionA', 'anterior', OLD.id_publicacion_a::text),
            jsonb_build_object('campo', 'idPublicacionB', 'anterior', OLD.id_publicacion_b::text),
            jsonb_build_object('campo', 'idPerfilA', 'anterior', OLD.id_perfil_a::text),
            jsonb_build_object('campo', 'idPerfilB', 'anterior', OLD.id_perfil_b::text),
            jsonb_build_object('campo', 'estado', 'anterior', OLD.estado)
        );
        PERFORM fn_auditoria_registrar(
            'colaboracion_automatica',
            OLD.id_colaboracion_automatica,
            'COLABORACION_AUTOMATICA_ELIMINADA',
            'DELETE',
            v_detalle);
        RETURN OLD;
    END IF;

    IF OLD.estado IS DISTINCT FROM NEW.estado THEN
        v_evento := CASE NEW.estado
            WHEN 'CONFIRMADA' THEN 'COLABORACION_AUTOMATICA_CONFIRMADA'
            WHEN 'RECHAZADA' THEN 'COLABORACION_AUTOMATICA_RECHAZADA'
            WHEN 'CANCELADA' THEN 'COLABORACION_AUTOMATICA_CANCELADA'
            WHEN 'DISUELTA' THEN 'COLABORACION_AUTOMATICA_DISUELTA'
            ELSE NULL
        END;
        IF v_evento IS NOT NULL THEN
            v_detalle := jsonb_build_array(
                jsonb_build_object('campo', 'estado', 'anterior', OLD.estado, 'nuevo', NEW.estado),
                jsonb_build_object('campo', 'estadoPerfilA', 'anterior', OLD.estado_perfil_a, 'nuevo', NEW.estado_perfil_a),
                jsonb_build_object('campo', 'estadoPerfilB', 'anterior', OLD.estado_perfil_b, 'nuevo', NEW.estado_perfil_b),
                jsonb_build_object('campo', 'idPublicacionA', 'nuevo', NEW.id_publicacion_a::text),
                jsonb_build_object('campo', 'idPublicacionB', 'nuevo', NEW.id_publicacion_b::text)
            );
            PERFORM fn_auditoria_registrar(
                'colaboracion_automatica',
                NEW.id_colaboracion_automatica,
                v_evento,
                'UPDATE',
                v_detalle);
        END IF;
    ELSIF OLD.estado_perfil_a IS DISTINCT FROM NEW.estado_perfil_a
            OR OLD.estado_perfil_b IS DISTINCT FROM NEW.estado_perfil_b THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'estadoPerfilA', 'anterior', OLD.estado_perfil_a, 'nuevo', NEW.estado_perfil_a),
            jsonb_build_object('campo', 'estadoPerfilB', 'anterior', OLD.estado_perfil_b, 'nuevo', NEW.estado_perfil_b),
            jsonb_build_object('campo', 'idPerfilA', 'nuevo', NEW.id_perfil_a::text),
            jsonb_build_object('campo', 'idPerfilB', 'nuevo', NEW.id_perfil_b::text)
        );
        PERFORM fn_auditoria_registrar(
            'colaboracion_automatica',
            NEW.id_colaboracion_automatica,
            'COLABORACION_AUTOMATICA_RESPONDIDA',
            'UPDATE',
            v_detalle);
    END IF;

    IF OLD.id_publicacion_a IS DISTINCT FROM NEW.id_publicacion_a
            OR OLD.id_publicacion_b IS DISTINCT FROM NEW.id_publicacion_b THEN
        v_detalle := jsonb_build_array(
            jsonb_build_object('campo', 'idPublicacionA', 'anterior', OLD.id_publicacion_a::text, 'nuevo', NEW.id_publicacion_a::text),
            jsonb_build_object('campo', 'idPublicacionB', 'anterior', OLD.id_publicacion_b::text, 'nuevo', NEW.id_publicacion_b::text)
        );
        PERFORM fn_auditoria_registrar(
            'colaboracion_automatica',
            NEW.id_colaboracion_automatica,
            'COLABORACION_AUTOMATICA_PUBLICACION_ELIMINADA',
            'UPDATE',
            v_detalle);
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_auditar_colaboracion_automatica ON colaboracion_automatica;
CREATE TRIGGER trg_auditar_colaboracion_automatica
    AFTER INSERT OR UPDATE OR DELETE ON colaboracion_automatica
    FOR EACH ROW EXECUTE FUNCTION fn_auditar_colaboracion_automatica();

COMMIT;
