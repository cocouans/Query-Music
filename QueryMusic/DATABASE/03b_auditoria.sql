-- 03b_auditoria.sql | Auditoría de suscripciones (QueryMusic)

-- 1. Tabla de bitácora para registrar cambios en suscripciones
DROP TABLE IF EXISTS facturacion.auditoria_suscripcion;

CREATE TABLE facturacion.auditoria_suscripcion (
    id_auditoria    SERIAL PRIMARY KEY,
    operacion       varchar(10) NOT NULL,
    id_suscripcion  integer NOT NULL,
    id_usuario      integer NOT NULL,
    estado_anterior integer,
    estado_nuevo    integer,
    monto_anterior  numeric(10, 2),
    monto_nuevo     numeric(10, 2),
    usuario_bd      varchar(100) NOT NULL DEFAULT CURRENT_USER,
    fecha_hora      timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. Función de auditoría (SECURITY DEFINER con SESSION_USER; omite UPDATE sin cambios)
CREATE OR REPLACE FUNCTION facturacion.fn_tg_auditoria_suscripcion()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = facturacion, pg_temp
AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF OLD.id_estado_pago IS NOT DISTINCT FROM NEW.id_estado_pago
           AND OLD.monto IS NOT DISTINCT FROM NEW.monto THEN
            RETURN NEW;
        END IF;

        INSERT INTO facturacion.auditoria_suscripcion (
            operacion, id_suscripcion, id_usuario,
            estado_anterior, estado_nuevo, monto_anterior, monto_nuevo,
            usuario_bd
        ) VALUES (
            'UPDATE', OLD.id_suscripcion, OLD.id_usuario,
            OLD.id_estado_pago, NEW.id_estado_pago, OLD.monto, NEW.monto,
            SESSION_USER
        );
        RETURN NEW;

    ELSIF TG_OP = 'DELETE' THEN
        INSERT INTO facturacion.auditoria_suscripcion (
            operacion, id_suscripcion, id_usuario,
            estado_anterior, estado_nuevo, monto_anterior, monto_nuevo,
            usuario_bd
        ) VALUES (
            'DELETE', OLD.id_suscripcion, OLD.id_usuario,
            OLD.id_estado_pago, NULL, OLD.monto, NULL,
            SESSION_USER
        );
        RETURN OLD;
    END IF;

    RETURN NULL;
END;
$$;

-- 3. Trigger AFTER UPDATE OR DELETE sobre facturacion.suscripcion
DROP TRIGGER IF EXISTS tg_auditoria_suscripcion ON facturacion.suscripcion;

CREATE TRIGGER tg_auditoria_suscripcion
AFTER UPDATE OR DELETE ON facturacion.suscripcion
FOR EACH ROW
EXECUTE FUNCTION facturacion.fn_tg_auditoria_suscripcion();
