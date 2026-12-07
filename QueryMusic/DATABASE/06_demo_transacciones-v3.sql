-- 06_demo_transacciones.sql (user_app)

-- PARTE A: SAVEPOINT
BEGIN;

INSERT INTO usuarios.playlist (nombre_lista, id_usuario)
VALUES ('Playlist demo SAVEPOINT', (SELECT MIN(id_usuario) FROM usuarios.usuario));

SAVEPOINT sp_antes_suscripcion;

-- Falla por trigger de validación
INSERT INTO facturacion.suscripcion
  (monto, fecha_inicio, fecha_pago, fecha_fin, id_estado_pago, id_usuario, descripcion)
VALUES
  (-5, now(), now(), now() + INTERVAL '30 days', 1,
   (SELECT MIN(id_usuario) FROM usuarios.usuario), 'Debe fallar');

ROLLBACK TO SAVEPOINT sp_antes_suscripcion;

SELECT nombre_lista FROM usuarios.playlist WHERE nombre_lista = 'Playlist demo SAVEPOINT';
SELECT COUNT(*) AS suscripciones_demo FROM facturacion.suscripcion WHERE descripcion = 'Debe fallar';

COMMIT;

-- DELETE FROM usuarios.playlist WHERE nombre_lista = 'Playlist demo SAVEPOINT';


-- PARTE B1: READ COMMITTED (2 sesiones)
-- Prep: CALL facturacion.sp_registrar_suscripcion((SELECT MIN(id_usuario) FROM usuarios.usuario));

-- SESIÓN A
BEGIN ISOLATION LEVEL READ COMMITTED;
SELECT id_suscripcion, monto FROM facturacion.suscripcion
 WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);

-- SESIÓN B (otra pestaña)
-- BEGIN;
-- UPDATE facturacion.suscripcion SET monto = 99.00
--  WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);
-- COMMIT;

-- SESIÓN A
SELECT id_suscripcion, monto FROM facturacion.suscripcion
 WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);
COMMIT;


-- PARTE B2: REPEATABLE READ (2 sesiones)

-- SESIÓN A
BEGIN ISOLATION LEVEL REPEATABLE READ;
SELECT id_suscripcion, monto FROM facturacion.suscripcion
 WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);

-- SESIÓN B (otra pestaña)
-- BEGIN;
-- UPDATE facturacion.suscripcion SET monto = 120.00
--  WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);
-- COMMIT;

-- SESIÓN A (snapshot + error 40001)
SELECT id_suscripcion, monto FROM facturacion.suscripcion
 WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);

UPDATE facturacion.suscripcion SET monto = 150.00
 WHERE id_suscripcion = (SELECT MAX(id_suscripcion) FROM facturacion.suscripcion);
ROLLBACK;


-- AUDITORÍA (user_auditor / postgres)
SELECT operacion, id_suscripcion, monto_anterior, monto_nuevo, usuario_bd, fecha_hora
  FROM facturacion.auditoria_suscripcion
 ORDER BY id_auditoria DESC LIMIT 5;
