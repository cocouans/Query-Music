-- 03_triggers.sql | Triggers del sistema (QueryMusic)

-- TRIGGER 1 (BEFORE): Evita doble "Me gusta" por usuario y canción
CREATE OR REPLACE FUNCTION usuarios.fn_tg_me_gusta_unico()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.me_gusta = 1 THEN
        IF EXISTS (
            SELECT 1
            FROM usuarios.usuario_cancion
            WHERE id_usuario = NEW.id_usuario
              AND id_cancion = NEW.id_cancion
              AND me_gusta = 1
              AND id_usuario_cancion <> COALESCE(NEW.id_usuario_cancion, -1)
        ) THEN
            RAISE EXCEPTION 'El usuario % ya dio me gusta a la canción %.', NEW.id_usuario, NEW.id_cancion;
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS tg_me_gusta_unico ON usuarios.usuario_cancion;

CREATE TRIGGER tg_me_gusta_unico
BEFORE INSERT OR UPDATE OF me_gusta ON usuarios.usuario_cancion
FOR EACH ROW
EXECUTE FUNCTION usuarios.fn_tg_me_gusta_unico();


-- TRIGGER 2 (BEFORE): Valida monto positivo y fechas coherentes en suscripción
CREATE OR REPLACE FUNCTION facturacion.fn_tg_validar_suscripcion()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.monto <= 0 THEN
        RAISE EXCEPTION 'El monto de la suscripción debe ser mayor a 0 (recibido: %).', NEW.monto;
    END IF;

    IF NEW.fecha_fin <= NEW.fecha_inicio THEN
        RAISE EXCEPTION 'La fecha_fin (%) debe ser posterior a fecha_inicio (%).', NEW.fecha_fin, NEW.fecha_inicio;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS tg_validar_suscripcion ON facturacion.suscripcion;

CREATE TRIGGER tg_validar_suscripcion
BEFORE INSERT OR UPDATE ON facturacion.suscripcion
FOR EACH ROW
EXECUTE FUNCTION facturacion.fn_tg_validar_suscripcion();


-- TRIGGER 3 (AFTER): Crea la playlist automática 'Mis Favoritas' al registrar un usuario
CREATE OR REPLACE FUNCTION usuarios.fn_tg_crear_playlist_default()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    INSERT INTO usuarios.playlist (nombre_lista, id_usuario)
    VALUES ('Mis Favoritas', NEW.id_usuario);

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS tg_crear_playlist_default ON usuarios.usuario;

CREATE TRIGGER tg_crear_playlist_default
AFTER INSERT ON usuarios.usuario
FOR EACH ROW
EXECUTE FUNCTION usuarios.fn_tg_crear_playlist_default();
