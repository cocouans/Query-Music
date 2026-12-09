-- 02_procedimientos.sql | Procedimientos almacenados del sistema (QueryMusic)

-- PROCEDIMIENTO 1: Registra una suscripción de $79.00 encadenando 30 días desde la última vigente
CREATE OR REPLACE PROCEDURE facturacion.sp_registrar_suscripcion(
    p_id_usuario     integer,
    p_id_estado_pago integer DEFAULT 1,
    p_descripcion    text DEFAULT 'Plan Mensual Estándar'
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_monto_fijo   CONSTANT numeric(10, 2) := 79.00;
    v_fecha_inicio timestamp;
    v_fecha_fin    timestamp;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM usuarios.usuario WHERE id_usuario = p_id_usuario) THEN
        RAISE EXCEPTION 'El usuario % no existe.', p_id_usuario;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM facturacion.catalogo_pago WHERE id_estado_pago = p_id_estado_pago) THEN
        RAISE EXCEPTION 'El estado de pago % no es válido.', p_id_estado_pago;
    END IF;

    v_fecha_inicio := facturacion.fn_fecha_proxima_suscripcion(p_id_usuario);
    v_fecha_fin := v_fecha_inicio + INTERVAL '30 days';

    INSERT INTO facturacion.suscripcion (
        monto, fecha_inicio, fecha_pago, fecha_fin, id_estado_pago, id_usuario, descripcion
    ) VALUES (
        v_monto_fijo, v_fecha_inicio, CURRENT_TIMESTAMP, v_fecha_fin, p_id_estado_pago, p_id_usuario, p_descripcion
    );
END;
$$;


-- PROCEDIMIENTO 2: Registra una reproducción o un "Me gusta" en el historial de actividad
CREATE OR REPLACE PROCEDURE usuarios.sp_registrar_actividad(
    p_id_usuario integer,
    p_id_cancion integer,
    p_me_gusta   smallint DEFAULT 0
)
LANGUAGE plpgsql
AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM usuarios.usuario WHERE id_usuario = p_id_usuario) THEN
        RAISE EXCEPTION 'El usuario % no existe.', p_id_usuario;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM musica.cancion WHERE id_cancion = p_id_cancion) THEN
        RAISE EXCEPTION 'La canción % no existe.', p_id_cancion;
    END IF;

    INSERT INTO usuarios.usuario_cancion (id_usuario, id_cancion, me_gusta)
    VALUES (p_id_usuario, p_id_cancion, p_me_gusta);
END;
$$;


-- PROCEDIMIENTO 3: Agrega una canción a una playlist calculando el siguiente orden de reproducción
CREATE OR REPLACE PROCEDURE usuarios.sp_agregar_cancion_playlist(
    p_id_playlist integer,
    p_id_cancion  integer
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_siguiente_orden integer;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM usuarios.playlist WHERE id_playlist = p_id_playlist) THEN
        RAISE EXCEPTION 'La playlist % no existe.', p_id_playlist;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM musica.cancion WHERE id_cancion = p_id_cancion) THEN
        RAISE EXCEPTION 'La canción % no existe.', p_id_cancion;
    END IF;

    IF EXISTS (
        SELECT 1 FROM usuarios.playlist_cancion
        WHERE id_playlist = p_id_playlist AND id_cancion = p_id_cancion
    ) THEN
        RAISE EXCEPTION 'La canción % ya se encuentra en la playlist %.', p_id_cancion, p_id_playlist;
    END IF;

    SELECT COALESCE(MAX(orden_reproduccion), 0) + 1
    INTO v_siguiente_orden
    FROM usuarios.playlist_cancion
    WHERE id_playlist = p_id_playlist;

    INSERT INTO usuarios.playlist_cancion (id_playlist, id_cancion, orden_reproduccion)
    VALUES (p_id_playlist, p_id_cancion, v_siguiente_orden);
END;
$$;


-- PROCEDIMIENTO 4: Cambia el estado de una suscripción vigente a "Cancelado"
CREATE OR REPLACE PROCEDURE facturacion.sp_cancelar_suscripcion(
    p_id_suscripcion integer
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_estado_actual integer;
    v_cancelado     integer;
BEGIN
    SELECT id_estado_pago INTO v_cancelado
    FROM facturacion.catalogo_pago WHERE estado_pago = 'Cancelado';

    IF v_cancelado IS NULL THEN
        RAISE EXCEPTION 'Falta el estado "Cancelado" en catalogo_pago.';
    END IF;

    SELECT id_estado_pago INTO v_estado_actual
    FROM facturacion.suscripcion WHERE id_suscripcion = p_id_suscripcion;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'La suscripción % no existe.', p_id_suscripcion;
    END IF;

    IF v_estado_actual = v_cancelado THEN
        RAISE EXCEPTION 'La suscripción % ya estaba cancelada.', p_id_suscripcion;
    END IF;

    UPDATE facturacion.suscripcion
    SET id_estado_pago = v_cancelado
    WHERE id_suscripcion = p_id_suscripcion;
END;
$$;
