package com.cocodan.QueryMusic;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class UsuarioActividadController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OperacionesService operacionesService;

    // Registrar usuario
    @PostMapping("/usuarios/registrar")
    public ResponseEntity<?> registrarUsuario(@RequestBody Map<String, String> body) {
        try {
            Integer id = jdbcTemplate.queryForObject(
                "INSERT INTO usuarios.usuario (username, email, password) VALUES (?, ?, ?) RETURNING id_usuario",
                Integer.class,
                body.get("nombre"), body.get("correo"), body.get("contrasena")
            );
            return ResponseEntity.ok(Map.of("id_usuario", id, "mensaje", "Usuario registrado correctamente"));
        } catch (DataAccessException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMostSpecificCause().getMessage()));
        }
    }

    // Login + estado de suscripción
    @PostMapping("/usuarios/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
            "SELECT id_usuario, username AS nombre_usuario, email AS correo, fecha_registro FROM usuarios.usuario WHERE email = ? AND password = ?",
            body.get("correo"), body.get("contrasena")
        );
        if (users.isEmpty()) {
            return ResponseEntity.status(401).body(Map.of("error", "Credenciales incorrectas"));
        }
        Map<String, Object> user = users.get(0);
        int idUsuario = ((Number) user.get("id_usuario")).intValue();
        user.put("suscripcion_activa", operacionesService.tieneSuscripcionActiva(idUsuario));
        return ResponseEntity.ok(user);
    }

    // Listar usuarios (sin contraseñas) para elegir en Match Musical
    @GetMapping("/usuarios/lista")
    public List<Map<String, Object>> listarUsuarios() {
        return jdbcTemplate.queryForList(
            "SELECT id_usuario, username, fecha_registro FROM usuarios.usuario ORDER BY id_usuario ASC"
        );
    }

    // Resumen completo de facturación, suscripciones y auditoría del usuario
    @GetMapping("/suscripciones/resumen/{idUsuario}")
    public ResponseEntity<?> resumenSuscripcion(@PathVariable int idUsuario) {
        try {
            Map<String, Object> res = new HashMap<>();
            res.put("activa", operacionesService.tieneSuscripcionActiva(idUsuario));
            res.put("proxima_fecha", operacionesService.fechaProximaSuscripcion(idUsuario));
            res.put("catalogo_pago", jdbcTemplate.queryForList(
                "SELECT id_estado_pago, estado_pago FROM facturacion.catalogo_pago ORDER BY id_estado_pago ASC"
            ));
            res.put("suscripciones", jdbcTemplate.queryForList(
                """
                SELECT s.id_suscripcion, s.monto, s.fecha_inicio, s.fecha_pago, s.fecha_fin,
                       s.id_estado_pago, cp.estado_pago, s.descripcion
                FROM facturacion.suscripcion s
                LEFT JOIN facturacion.catalogo_pago cp ON s.id_estado_pago = cp.id_estado_pago
                WHERE s.id_usuario = ?
                ORDER BY s.id_suscripcion DESC
                """,
                idUsuario
            ));
            return ResponseEntity.ok(res);
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Registrar suscripción (CALL facturacion.sp_registrar_suscripcion)
    @PostMapping("/suscripciones")
    public ResponseEntity<?> suscribir(
            @RequestParam int idUsuario,
            @RequestParam(defaultValue = "1") int idCatalogoPago,
            @RequestParam(defaultValue = "Plan Mensual Estándar") String descripcion) {
        try {
            operacionesService.registrarSuscripcion(idUsuario, idCatalogoPago, descripcion);
            return ResponseEntity.ok(Map.of("mensaje", "Suscripción registrada correctamente ($79.00)"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Cancelar suscripción (CALL facturacion.sp_cancelar_suscripcion)
    @PostMapping("/suscripciones/cancelar")
    public ResponseEntity<?> cancelarSuscripcion(@RequestParam int idSuscripcion) {
        try {
            operacionesService.cancelarSuscripcion(idSuscripcion);
            return ResponseEntity.ok(Map.of("mensaje", "Suscripción #" + idSuscripcion + " cancelada correctamente"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Verificar suscripción activa
    @GetMapping("/suscripciones/activa/{idUsuario}")
    public ResponseEntity<?> verificarSuscripcion(@PathVariable int idUsuario) {
        try {
            return ResponseEntity.ok(Map.of("activa", operacionesService.tieneSuscripcionActiva(idUsuario)));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Reproducir o dar Like (CALL usuarios.sp_registrar_actividad)
    @PostMapping("/actividad/interaccion")
    public ResponseEntity<?> interaccion(
            @RequestParam int idUsuario,
            @RequestParam int idCancion,
            @RequestParam(defaultValue = "0") int meGusta) {
        try {
            operacionesService.registrarInteraccion(idUsuario, idCancion, meGusta);
            return ResponseEntity.ok(Map.of("mensaje", "Actividad registrada vía procedimiento almacenado"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Quitar "Me gusta" (actualiza la fila existente; no crea otra)
    @PostMapping("/actividad/quitar-me-gusta")
    public ResponseEntity<?> quitarMeGusta(@RequestParam int idUsuario, @RequestParam int idCancion) {
        try {
            operacionesService.quitarMeGusta(idUsuario, idCancion);
            return ResponseEntity.ok(Map.of("mensaje", "Me gusta eliminado"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Historial de reproducciones
    @GetMapping("/actividad/historial/{idUsuario}")
    public List<Map<String, Object>> historialUsuario(@PathVariable int idUsuario) {
        String sql = """
            SELECT uc.id_usuario_cancion, uc.fecha_hora, uc.me_gusta,
                   c.id_cancion, c.nombre_cancion, c.duracion_segundos, c.url_archivo,
                   al.nombre_album, al.url_portada, ar.nombre_artista
            FROM usuarios.usuario_cancion uc
            JOIN musica.cancion c ON uc.id_cancion = c.id_cancion
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            WHERE uc.id_usuario = ?
            ORDER BY uc.fecha_hora DESC NULLS LAST, uc.id_usuario_cancion DESC
            LIMIT 100
            """;
        return jdbcTemplate.queryForList(sql, idUsuario);
    }

    // Canciones con Me gusta (Favoritos)
    @GetMapping("/actividad/favoritos/{idUsuario}")
    public List<Map<String, Object>> favoritosUsuario(@PathVariable int idUsuario) {
        String sql = """
            SELECT DISTINCT ON (c.id_cancion)
                   c.id_cancion, c.nombre_cancion, c.duracion_segundos, c.url_archivo,
                   al.nombre_album, al.url_portada, ar.nombre_artista, uc.fecha_hora
            FROM usuarios.usuario_cancion uc
            JOIN musica.cancion c ON uc.id_cancion = c.id_cancion
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            WHERE uc.id_usuario = ? AND uc.me_gusta = 1
            ORDER BY c.id_cancion, uc.fecha_hora DESC NULLS LAST
            """;
        return jdbcTemplate.queryForList(sql, idUsuario);
    }

    // Match musical con INTERSECT
    @GetMapping("/actividad/match")
    public List<Map<String, Object>> matchMusical(@RequestParam int u1, @RequestParam int u2) {
        String sql = """
            SELECT c.id_cancion, c.nombre_cancion, c.duracion_segundos, c.url_archivo,
                   al.nombre_album, al.url_portada, ar.nombre_artista
            FROM musica.cancion c
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            WHERE c.id_cancion IN (
                SELECT id_cancion FROM usuarios.usuario_cancion WHERE id_usuario = ? AND me_gusta = 1
                INTERSECT
                SELECT id_cancion FROM usuarios.usuario_cancion WHERE id_usuario = ? AND me_gusta = 1
            )
            """;
        return jdbcTemplate.queryForList(sql, u1, u2);
    }

        // Favoritos que aún no están en ninguna playlist (EXCEPT)
    @GetMapping("/actividad/sin-playlist/{idUsuario}")
    public List<Map<String, Object>> favoritosSinPlaylist(@PathVariable int idUsuario) {
        String sql = """
            SELECT c.id_cancion, c.nombre_cancion
            FROM usuarios.usuario_cancion uc
            JOIN musica.cancion c ON uc.id_cancion = c.id_cancion
            WHERE uc.id_usuario = ? AND uc.me_gusta = 1
            EXCEPT
            SELECT c.id_cancion, c.nombre_cancion
            FROM usuarios.playlist_cancion pc
            JOIN usuarios.playlist p ON pc.id_playlist = p.id_playlist
            JOIN musica.cancion c    ON pc.id_cancion = c.id_cancion
            WHERE p.id_usuario = ?
            ORDER BY nombre_cancion
            """;
        return jdbcTemplate.queryForList(sql, idUsuario, idUsuario);
    }

    // Listar playlists de un usuario
    @GetMapping("/playlists/{idUsuario}")
    public List<Map<String, Object>> listarPlaylists(@PathVariable int idUsuario) {
        String sql = """
            SELECT p.id_playlist, p.nombre_lista AS nombre_playlist, p.fecha_creacion,
                   COUNT(pc.id_cancion) AS total_canciones
            FROM usuarios.playlist p
            LEFT JOIN usuarios.playlist_cancion pc ON p.id_playlist = pc.id_playlist
            WHERE p.id_usuario = ?
            GROUP BY p.id_playlist, p.nombre_lista, p.fecha_creacion
            ORDER BY p.id_playlist DESC
            """;
        return jdbcTemplate.queryForList(sql, idUsuario);
    }

    // Crear playlist
    @PostMapping("/playlists")
    public ResponseEntity<?> crearPlaylist(@RequestBody Map<String, Object> body) {
        try {
            int idUsuario = ((Number) body.get("idUsuario")).intValue();
            String nombre = String.valueOf(body.get("nombre")).trim();
            if (nombre.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "El nombre de la playlist no puede estar vacío"));
            }
            Integer idPlaylist = operacionesService.crearPlaylist(idUsuario, nombre);
            return ResponseEntity.ok(Map.of("id_playlist", idPlaylist, "mensaje", "Playlist creada correctamente"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Renombrar playlist
    @PutMapping("/playlists/{idPlaylist}")
    public ResponseEntity<?> renombrarPlaylist(@PathVariable int idPlaylist, @RequestBody Map<String, Object> body) {
        try {
            int idUsuario = ((Number) body.get("idUsuario")).intValue();
            String nombre = String.valueOf(body.get("nombre")).trim();
            if (nombre.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "El nuevo nombre no puede estar vacío"));
            }
            operacionesService.renombrarPlaylist(idPlaylist, idUsuario, nombre);
            return ResponseEntity.ok(Map.of("mensaje", "Nombre de playlist actualizado"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Eliminar playlist
    @DeleteMapping("/playlists/{idPlaylist}")
    public ResponseEntity<?> eliminarPlaylist(@PathVariable int idPlaylist, @RequestParam int idUsuario) {
        try {
            operacionesService.eliminarPlaylist(idPlaylist, idUsuario);
            return ResponseEntity.ok(Map.of("mensaje", "Playlist eliminada correctamente"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Ver canciones dentro de una playlist ordenadas por orden_reproduccion
    @GetMapping("/playlists/{idPlaylist}/canciones")
    public List<Map<String, Object>> listarCancionesPlaylist(@PathVariable int idPlaylist) {
        String sql = """
            SELECT pc.orden_reproduccion, c.id_cancion, c.nombre_cancion, c.duracion_segundos,
                   c.url_archivo, al.nombre_album, al.url_portada, ar.nombre_artista
            FROM usuarios.playlist_cancion pc
            JOIN musica.cancion c ON pc.id_cancion = c.id_cancion
            JOIN musica.album al ON c.id_album = al.id_album
            JOIN musica.artista ar ON al.id_artista = ar.id_artista
            WHERE pc.id_playlist = ?
            ORDER BY pc.orden_reproduccion ASC
            """;
        return jdbcTemplate.queryForList(sql, idPlaylist);
    }

    // Agregar canción a playlist (CALL usuarios.sp_agregar_cancion_playlist)
    @PostMapping("/playlists/agregar")
    public ResponseEntity<?> agregarAPlaylist(@RequestParam int idPlaylist, @RequestParam int idCancion) {
        try {
            operacionesService.agregarCancionPlaylist(idPlaylist, idCancion);
            return ResponseEntity.ok(Map.of("mensaje", "Canción agregada a la playlist"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Subir / Bajar canción en la playlist
    @PutMapping("/playlists/{idPlaylist}/reordenar")
    public ResponseEntity<?> reordenarPlaylist(
            @PathVariable int idPlaylist,
            @RequestParam int idCancion,
            @RequestParam String direccion) {
        try {
            operacionesService.moverCancionPlaylist(idPlaylist, idCancion, direccion);
            return ResponseEntity.ok(Map.of("mensaje", "Orden de reproducción actualizado"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Quitar canción de una playlist
    @DeleteMapping("/playlists/{idPlaylist}/canciones/{idCancion}")
    public ResponseEntity<?> quitarDePlaylist(@PathVariable int idPlaylist, @PathVariable int idCancion) {
        try {
            operacionesService.quitarCancionPlaylist(idPlaylist, idCancion);
            return ResponseEntity.ok(Map.of("mensaje", "Canción eliminada de la playlist"));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Top canciones con más likes (musica.fn_top_canciones_me_gusta)
    @GetMapping("/musica/top")
    public ResponseEntity<?> topCanciones(@RequestParam(defaultValue = "10") int limite) {
        try {
            return ResponseEntity.ok(operacionesService.topCancionesMeGusta(limite));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Catálogo por género (musica.fn_catalogo_por_genero)
    @GetMapping("/musica/genero/{idGenero}")
    public ResponseEntity<?> porGenero(@PathVariable int idGenero) {
        try {
            return ResponseEntity.ok(operacionesService.catalogoPorGenero(idGenero));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}