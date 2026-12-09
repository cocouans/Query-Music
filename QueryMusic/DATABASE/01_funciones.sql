-- 01_funciones.sql | Funciones almacenadas del sistema (QueryMusic)

-- FUNCIÓN 1: Calcula la fecha de inicio de la próxima suscripción (encadena si hay una activa)
CREATE OR REPLACE FUNCTION facturacion.fn_fecha_proxima_suscripcion(
    p_id_usuario integer
)
RETURNS timestamp
LANGUAGE plpgsql
AS $$
DECLARE
    v_ultima_fecha timestamp;
BEGIN
    SELECT MAX(s.fecha_fin)
    INTO v_ultima_fecha
    FROM facturacion.suscripcion s
    WHERE s.id_usuario = p_id_usuario
      AND s.id_estado_pago = 1
      AND s.fecha_fin > CURRENT_TIMESTAMP;

    IF v_ultima_fecha IS NOT NULL THEN
        RETURN v_ultima_fecha;
    ELSE
        RETURN CURRENT_TIMESTAMP;
    END IF;
END;
$$;


-- FUNCIÓN 2: Verifica si un usuario tiene una suscripción pagada vigente (true/false)
CREATE OR REPLACE FUNCTION usuarios.fn_tiene_suscripcion_activa(
    p_id_usuario integer
)
RETURNS boolean
LANGUAGE plpgsql
AS $$
DECLARE
    v_activa boolean;
BEGIN
    SELECT EXISTS (
        SELECT 1
        FROM facturacion.suscripcion s
        WHERE s.id_usuario = p_id_usuario
          AND s.id_estado_pago = 1
          AND CURRENT_TIMESTAMP BETWEEN s.fecha_inicio AND s.fecha_fin
    ) INTO v_activa;

    RETURN v_activa;
END;
$$;


-- FUNCIÓN 3 (RETURNS TABLE): Devuelve el catálogo de canciones filtrado por género
CREATE OR REPLACE FUNCTION musica.fn_catalogo_por_genero(
    p_id_genero integer
)
RETURNS TABLE (
    id_cancion        integer,
    nombre_cancion    varchar,
    artista           varchar,
    album             varchar,
    duracion_segundos integer
)
LANGUAGE plpgsql
AS $$
BEGIN
    RETURN QUERY
    SELECT
        c.id_cancion,
        c.nombre_cancion,
        ar.nombre_artista,
        al.nombre_album,
        c.duracion_segundos
    FROM musica.cancion c
    JOIN musica.album al ON c.id_album = al.id_album
    JOIN musica.artista ar ON al.id_artista = ar.id_artista
    WHERE c.id_genero = p_id_genero
    ORDER BY ar.nombre_artista, c.nombre_cancion;
END;
$$;


-- FUNCIÓN 4 (RETURNS TABLE): Obtiene el top de canciones con mayor cantidad de "Me gusta"
CREATE OR REPLACE FUNCTION musica.fn_top_canciones_me_gusta(
    p_limite integer DEFAULT 10
)
RETURNS TABLE (
    id_cancion     integer,
    nombre_cancion varchar,
    artista        varchar,
    total_likes    bigint
)
LANGUAGE plpgsql
AS $$
BEGIN
    RETURN QUERY
    SELECT
        c.id_cancion,
        c.nombre_cancion,
        ar.nombre_artista,
        COUNT(uc.id_usuario_cancion) AS total_likes
    FROM usuarios.usuario_cancion uc
    JOIN musica.cancion c ON uc.id_cancion = c.id_cancion
    JOIN musica.album al ON c.id_album = al.id_album
    JOIN musica.artista ar ON al.id_artista = ar.id_artista
    WHERE uc.me_gusta = 1
    GROUP BY c.id_cancion, c.nombre_cancion, ar.nombre_artista
    ORDER BY total_likes DESC, c.nombre_cancion ASC
    LIMIT p_limite;
END;
$$;
