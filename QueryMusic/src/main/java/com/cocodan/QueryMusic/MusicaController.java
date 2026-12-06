package com.cocodan.QueryMusic;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/musica")
public class MusicaController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ImportadorMusicaService importadorService;

    // 1. Catálogo completo
    @GetMapping("/canciones")
    public List<Map<String, Object>> listarCanciones(@RequestParam(defaultValue = "500") int limite, @RequestParam(defaultValue = "0") int offset) {
        String sql = """
            SELECT c.id_cancion, c.nombre_cancion, c.duracion_segundos, c.url_archivo,
                   al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada,
                   ar.id_artista, ar.nombre_artista, g.id_genero, g.nombre_genero
            FROM musica.cancion c
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            JOIN musica.genero g ON c.id_genero = g.id_genero
            ORDER BY c.id_cancion DESC
            LIMIT ? OFFSET ?
            """;
        return jdbcTemplate.queryForList(sql, Math.min(Math.max(limite, 1), 2000), Math.max(offset, 0));
    }

    // 2. Listar géneros con conteo de canciones
    @GetMapping("/generos")
    public List<Map<String, Object>> listarGeneros() {
        String sql = """
            SELECT g.id_genero, g.nombre_genero, COUNT(c.id_cancion) AS total_canciones
            FROM musica.genero g
            LEFT JOIN musica.cancion c ON c.id_genero = g.id_genero
            GROUP BY g.id_genero, g.nombre_genero
            ORDER BY total_canciones DESC, g.nombre_genero ASC
            """;
        return jdbcTemplate.queryForList(sql);
    }

    // 3. Listar álbumes con año, portada y total de canciones
    @GetMapping("/albumes")
    public List<Map<String, Object>> listarAlbumes() {
        String sql = """
            SELECT al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada,
                   ar.id_artista, ar.nombre_artista, COUNT(c.id_cancion) AS total_canciones
            FROM musica.album al
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            LEFT JOIN musica.cancion c ON c.id_album = al.id_album
            GROUP BY al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada, ar.id_artista, ar.nombre_artista
            ORDER BY al.anio_lanzamiento DESC NULLS LAST, al.nombre_album ASC
            """;
        return jdbcTemplate.queryForList(sql);
    }

    // Álbumes al azar para el inicio
    @GetMapping("/albumes/aleatorios")
    public List<Map<String, Object>> albumesAleatorios(@RequestParam(defaultValue = "12") int limite) {
        String sql = """
            SELECT al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada,
                   ar.id_artista, ar.nombre_artista, COUNT(c.id_cancion) AS total_canciones
            FROM musica.album al
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            JOIN musica.cancion c ON c.id_album = al.id_album
            GROUP BY al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada, ar.id_artista, ar.nombre_artista
            ORDER BY random()
            LIMIT ?
            """;
        return jdbcTemplate.queryForList(sql, Math.min(Math.max(limite, 1), 40));
    }

    // 4. Canciones de un álbum específico
    @GetMapping("/albumes/{idAlbum}/canciones")
    public List<Map<String, Object>> cancionesDeAlbum(@PathVariable int idAlbum) {
        String sql = """
            SELECT c.id_cancion, c.nombre_cancion, c.duracion_segundos, c.url_archivo,
                   al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada,
                   ar.id_artista, ar.nombre_artista, g.nombre_genero
            FROM musica.cancion c
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            JOIN musica.genero g ON c.id_genero = g.id_genero
            WHERE al.id_album = ?
            ORDER BY c.id_cancion ASC
            """;
        return jdbcTemplate.queryForList(sql, idAlbum);
    }

    // 5. Canciones de un artista específico
    @GetMapping("/artistas/{idArtista}/canciones")
    public List<Map<String, Object>> cancionesDeArtista(@PathVariable int idArtista) {
        String sql = """
            SELECT c.id_cancion, c.nombre_cancion, c.duracion_segundos, c.url_archivo,
                   al.id_album, al.nombre_album, al.anio_lanzamiento, al.url_portada,
                   ar.id_artista, ar.nombre_artista, g.nombre_genero
            FROM musica.cancion c
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            JOIN musica.genero g ON c.id_genero = g.id_genero
            WHERE ar.id_artista = ?
            ORDER BY al.anio_lanzamiento DESC NULLS LAST, c.id_cancion ASC
            """;
        return jdbcTemplate.queryForList(sql, idArtista);
    }

    // 6. Buscador global usando UNION con portada y audio
    @GetMapping("/buscar")
    public List<Map<String, Object>> buscar(@RequestParam String q) {
        String patron = "%" + q + "%";
        String sql = """
            SELECT ar.id_artista AS id,
                   'Artista' AS tipo,
                   ar.nombre_artista AS nombre,
                   'Artista' AS subtitulo,
                   (SELECT al.url_portada FROM musica.album al
                    WHERE al.id_artista = ar.id_artista AND al.url_portada IS NOT NULL
                    LIMIT 1) AS url_portada,
                   NULL::text AS url_archivo
            FROM musica.artista ar
            WHERE ar.nombre_artista ILIKE ?
            UNION
            SELECT al.id_album AS id,
                   'Album' AS tipo,
                   al.nombre_album AS nombre,
                   ar.nombre_artista AS subtitulo,
                   al.url_portada AS url_portada,
                   NULL::text AS url_archivo
            FROM musica.album al
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            WHERE al.nombre_album ILIKE ?
            UNION
            SELECT c.id_cancion AS id,
                   'Cancion' AS tipo,
                   c.nombre_cancion AS nombre,
                   ar.nombre_artista || ' — ' || al.nombre_album AS subtitulo,
                   al.url_portada AS url_portada,
                   c.url_archivo AS url_archivo
            FROM musica.cancion c
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            WHERE c.nombre_cancion ILIKE ?
               OR ar.nombre_artista ILIKE ?
               OR al.nombre_album ILIKE ?
            ORDER BY tipo, nombre
            """;
        return jdbcTemplate.queryForList(sql, patron, patron, patron, patron, patron);
    }

    // 7. Importador de iTunes
    @PostMapping("/importar")
    public Map<String, String> importar(@RequestParam String artista, @RequestParam(defaultValue = "20") int limite) {
        String resultado = importadorService.importarPorArtista(artista, limite);
        return Map.of("mensaje", resultado);
    }
}