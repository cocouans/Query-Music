-- 05_consultas_conjuntos.sql | Operadores de conjuntos (UNION, EXCEPT, INTERSECT)

-- 1. UNION: catálogo unificado (artistas, álbumes y canciones)
SELECT id_artista AS id, 'Artista' AS tipo, nombre_artista AS nombre
FROM musica.artista
UNION
SELECT id_album AS id, 'Album' AS tipo, nombre_album AS nombre
FROM musica.album
UNION
SELECT id_cancion AS id, 'Cancion' AS tipo, nombre_cancion AS nombre
FROM musica.cancion
ORDER BY tipo, nombre;

-- 2. EXCEPT: usuarios sin ninguna suscripción registrada
SELECT id_usuario
FROM usuarios.usuario
EXCEPT
SELECT id_usuario
FROM facturacion.suscripcion;

-- 3. INTERSECT: match musical (canciones con Me gusta en común entre dos usuarios)
SELECT c.id_cancion, c.nombre_cancion
FROM musica.cancion c
WHERE c.id_cancion IN (
  SELECT id_cancion
  FROM usuarios.usuario_cancion
  WHERE id_usuario = 1 AND me_gusta = 1
  INTERSECT
  SELECT id_cancion
  FROM usuarios.usuario_cancion
  WHERE id_usuario = 2 AND me_gusta = 1
);
