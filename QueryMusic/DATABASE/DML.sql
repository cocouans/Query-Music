-- seeds.sql | Datos iniciales del sistema (QueryMusic)

-- 1. Usuarios iniciales de prueba
INSERT INTO usuarios.usuario (username, email, password)
VALUES
    ('cocouans', 'cocouans@cocodan.com', 'coco123'),
    ('uribedan', 'uribedan@cocodan.com', 'dani123');

-- 2. Catálogo de estados de pago
INSERT INTO facturacion.catalogo_pago (estado_pago)
VALUES
    ('Completado'),
    ('Pendiente'),
    ('Cancelado');
