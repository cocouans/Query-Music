-- =====================================================================
-- 04_rbac.sql | Control de acceso RBAC (roles, REVOKE PUBLIC, mínimo privilegio)
-- =====================================================================

BEGIN;

-- 0. Roles de BD sin privilegios de superusuario (auditor bloqueado a solo lectura)
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'user_app') THEN
    CREATE ROLE user_app LOGIN PASSWORD 'PasswordApp123!'
      NOSUPERUSER NOCREATEDB NOCREATEROLE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'user_auditor') THEN
    CREATE ROLE user_auditor LOGIN PASSWORD 'PasswordAuditor123!'
      NOSUPERUSER NOCREATEDB NOCREATEROLE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'user_dev') THEN
    CREATE ROLE user_dev LOGIN PASSWORD 'PasswordDev123!'
      NOSUPERUSER NOCREATEDB NOCREATEROLE;
  END IF;
END $$;

GRANT user_app, user_auditor TO postgres; -- Permite probar SET ROLE en sesiones de postgres
ALTER ROLE user_auditor SET default_transaction_read_only = on;

-- 1. Limpieza previa para re-ejecución idempotente
REVOKE ALL ON SCHEMA musica, usuarios, facturacion FROM user_app, user_auditor, user_dev;
REVOKE ALL ON ALL TABLES     IN SCHEMA musica, usuarios, facturacion FROM user_app, user_auditor, user_dev;
REVOKE ALL ON ALL SEQUENCES  IN SCHEMA musica, usuarios, facturacion FROM user_app, user_auditor, user_dev;
REVOKE ALL ON ALL FUNCTIONS  IN SCHEMA musica, usuarios, facturacion FROM user_app, user_auditor, user_dev;
REVOKE ALL ON ALL PROCEDURES IN SCHEMA musica, usuarios, facturacion FROM user_app, user_auditor, user_dev;

-- 2. Cierre de permisos por defecto heredados de PUBLIC
REVOKE ALL ON SCHEMA musica, usuarios, facturacion FROM PUBLIC;
REVOKE ALL ON ALL TABLES     IN SCHEMA musica, usuarios, facturacion FROM PUBLIC;
REVOKE ALL ON ALL SEQUENCES  IN SCHEMA musica, usuarios, facturacion FROM PUBLIC;
REVOKE ALL ON ALL FUNCTIONS  IN SCHEMA musica, usuarios, facturacion FROM PUBLIC;
REVOKE ALL ON ALL PROCEDURES IN SCHEMA musica, usuarios, facturacion FROM PUBLIC;

DO $$
BEGIN
  REVOKE CREATE ON SCHEMA public FROM PUBLIC;
EXCEPTION WHEN insufficient_privilege THEN
  RAISE NOTICE 'Omitido REVOKE CREATE ON SCHEMA public (sin privilegios de dueño en Supabase)';
END $$;

-- 3. user_app (Backend): mínimo privilegio, sin acceso a auditoría ni DELETE en catálogo
GRANT USAGE ON SCHEMA musica, usuarios, facturacion TO user_app;
GRANT SELECT, INSERT                 ON musica.artista, musica.album, musica.cancion, musica.genero TO user_app;
GRANT SELECT, INSERT                 ON usuarios.usuario          TO user_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON usuarios.playlist         TO user_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON usuarios.playlist_cancion TO user_app;
GRANT SELECT, INSERT, UPDATE         ON usuarios.usuario_cancion  TO user_app; -- UPDATE permite quitar "Me gusta"
GRANT SELECT                         ON facturacion.catalogo_pago TO user_app;
GRANT SELECT, INSERT, UPDATE         ON facturacion.suscripcion   TO user_app;

GRANT USAGE ON ALL SEQUENCES IN SCHEMA musica, usuarios TO user_app;
GRANT USAGE ON SEQUENCE facturacion.suscripcion_id_suscripcion_seq TO user_app;
GRANT EXECUTE ON ALL FUNCTIONS  IN SCHEMA musica, usuarios, facturacion TO user_app;
GRANT EXECUTE ON ALL PROCEDURES IN SCHEMA musica, usuarios, facturacion TO user_app;

-- 4. user_auditor: solo lectura (oculta columna password y restringe rutinas a consultas)
GRANT USAGE ON SCHEMA musica, usuarios, facturacion TO user_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA musica, facturacion TO user_auditor;
GRANT SELECT ON usuarios.playlist, usuarios.playlist_cancion, usuarios.usuario_cancion TO user_auditor;
GRANT SELECT (id_usuario, username, email, fecha_registro) ON usuarios.usuario TO user_auditor;

GRANT EXECUTE ON FUNCTION usuarios.fn_tiene_suscripcion_activa(integer)     TO user_auditor;
GRANT EXECUTE ON FUNCTION facturacion.fn_fecha_proxima_suscripcion(integer) TO user_auditor;
GRANT EXECUTE ON FUNCTION musica.fn_catalogo_por_genero(integer)            TO user_auditor;
GRANT EXECUTE ON FUNCTION musica.fn_top_canciones_me_gusta(integer)         TO user_auditor;

-- 5. user_dev: control total de esquemas para mantenimiento (no usar en backend)
GRANT USAGE, CREATE ON SCHEMA musica, usuarios, facturacion TO user_dev;
GRANT ALL ON ALL TABLES     IN SCHEMA musica, usuarios, facturacion TO user_dev;
GRANT ALL ON ALL SEQUENCES  IN SCHEMA musica, usuarios, facturacion TO user_dev;
GRANT ALL ON ALL FUNCTIONS  IN SCHEMA musica, usuarios, facturacion TO user_dev;
GRANT ALL ON ALL PROCEDURES IN SCHEMA musica, usuarios, facturacion TO user_dev;

-- 6. Reglas por defecto para objetos creados a futuro
ALTER DEFAULT PRIVILEGES REVOKE EXECUTE ON ROUTINES FROM PUBLIC;

ALTER DEFAULT PRIVILEGES IN SCHEMA musica, usuarios, facturacion
  GRANT USAGE, SELECT ON SEQUENCES TO user_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA musica, usuarios, facturacion
  GRANT EXECUTE ON ROUTINES TO user_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA musica, usuarios, facturacion
  GRANT SELECT ON TABLES TO user_auditor;
ALTER DEFAULT PRIVILEGES IN SCHEMA musica, usuarios, facturacion
  GRANT ALL ON TABLES TO user_dev;
ALTER DEFAULT PRIVILEGES IN SCHEMA musica, usuarios, facturacion
  GRANT ALL ON SEQUENCES TO user_dev;
ALTER DEFAULT PRIVILEGES IN SCHEMA musica, usuarios, facturacion
  GRANT ALL ON ROUTINES TO user_dev;

COMMIT;
