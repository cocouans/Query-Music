package com.cocodan.QueryMusic;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class OperacionesService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // 1. CALL facturacion.sp_registrar_suscripcion
    @Transactional(rollbackFor = Exception.class)
    public void registrarSuscripcion(int idUsuario, int idEstadoPago, String descripcion) {
        try {
            jdbcTemplate.update(
                "CALL facturacion.sp_registrar_suscripcion(?, ?, ?)",
                idUsuario, idEstadoPago, descripcion
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error de BD (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 2. CALL facturacion.sp_cancelar_suscripcion
    @Transactional(rollbackFor = Exception.class)
    public void cancelarSuscripcion(int idSuscripcion) {
        try {
            jdbcTemplate.update("CALL facturacion.sp_cancelar_suscripcion(?)", idSuscripcion);
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al cancelar suscripción (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 3. CALL usuarios.sp_registrar_actividad
    @Transactional(rollbackFor = Exception.class)
    public void registrarInteraccion(int idUsuario, int idCancion, int meGusta) {
        try {
            jdbcTemplate.update(
                "CALL usuarios.sp_registrar_actividad(?, ?, CAST(? AS SMALLINT))",
                idUsuario, idCancion, (short) meGusta
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error en actividad (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 3b. Quitar "Me gusta": pasa me_gusta de 1 a 0 (el trigger solo valida el paso a 1)
    @Transactional(rollbackFor = Exception.class)
    public void quitarMeGusta(int idUsuario, int idCancion) {
        try {
            jdbcTemplate.update(
                "UPDATE usuarios.usuario_cancion SET me_gusta = 0 WHERE id_usuario = ? AND id_cancion = ? AND me_gusta = 1",
                idUsuario, idCancion
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al quitar me gusta (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 4. Crear playlist
    @Transactional(rollbackFor = Exception.class)
    public Integer crearPlaylist(int idUsuario, String nombreLista) {
        try {
            return jdbcTemplate.queryForObject(
                "INSERT INTO usuarios.playlist (nombre_lista, id_usuario) VALUES (?, ?) RETURNING id_playlist",
                Integer.class, nombreLista, idUsuario
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al crear playlist (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 5. Renombrar playlist
    @Transactional(rollbackFor = Exception.class)
    public void renombrarPlaylist(int idPlaylist, int idUsuario, String nuevoNombre) {
        try {
            int filas = jdbcTemplate.update(
                "UPDATE usuarios.playlist SET nombre_lista = ? WHERE id_playlist = ? AND id_usuario = ?",
                nuevoNombre, idPlaylist, idUsuario
            );
            if (filas == 0) {
                throw new RuntimeException("No se encontró la playlist o no pertenece a tu usuario.");
            }
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al renombrar playlist (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 6. Eliminar playlist y sus canciones
    @Transactional(rollbackFor = Exception.class)
    public void eliminarPlaylist(int idPlaylist, int idUsuario) {
        try {
            jdbcTemplate.update(
                """
                DELETE FROM usuarios.playlist_cancion
                WHERE id_playlist = ?
                  AND EXISTS (SELECT 1 FROM usuarios.playlist WHERE id_playlist = ? AND id_usuario = ?)
                """,
                idPlaylist, idPlaylist, idUsuario
            );
            int filas = jdbcTemplate.update(
                "DELETE FROM usuarios.playlist WHERE id_playlist = ? AND id_usuario = ?",
                idPlaylist, idUsuario
            );
            if (filas == 0) {
                throw new RuntimeException("No se pudo eliminar la playlist.");
            }
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al eliminar playlist (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 7. CALL usuarios.sp_agregar_cancion_playlist
    @Transactional(rollbackFor = Exception.class)
    public void agregarCancionPlaylist(int idPlaylist, int idCancion) {
        try {
            jdbcTemplate.update(
                "CALL usuarios.sp_agregar_cancion_playlist(?, ?)",
                idPlaylist, idCancion
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al agregar a playlist (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 8. Quitar canción de playlist
    @Transactional(rollbackFor = Exception.class)
    public void quitarCancionPlaylist(int idPlaylist, int idCancion) {
        try {
            jdbcTemplate.update(
                "DELETE FROM usuarios.playlist_cancion WHERE id_playlist = ? AND id_cancion = ?",
                idPlaylist, idCancion
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al quitar canción (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 9. Reordenar canción en playlist (intercambio atómico de orden_reproduccion)
    @Transactional(rollbackFor = Exception.class)
    public void moverCancionPlaylist(int idPlaylist, int idCancion, String direccion) {
        try {
            List<Map<String, Object>> tracks = jdbcTemplate.queryForList(
                "SELECT id_cancion, orden_reproduccion FROM usuarios.playlist_cancion WHERE id_playlist = ? ORDER BY orden_reproduccion ASC",
                idPlaylist
            );

            int idx = -1;
            for (int i = 0; i < tracks.size(); i++) {
                if (((Number) tracks.get(i).get("id_cancion")).intValue() == idCancion) {
                    idx = i;
                    break;
                }
            }
            if (idx == -1) return;

            int destino = "up".equalsIgnoreCase(direccion) ? idx - 1 : idx + 1;
            if (destino < 0 || destino >= tracks.size()) return;

            int idActual = ((Number) tracks.get(idx).get("id_cancion")).intValue();
            int ordenActual = ((Number) tracks.get(idx).get("orden_reproduccion")).intValue();
            int idVecina = ((Number) tracks.get(destino).get("id_cancion")).intValue();
            int ordenVecina = ((Number) tracks.get(destino).get("orden_reproduccion")).intValue();

            int ordenTemporal = ((Number) tracks.get(tracks.size() - 1).get("orden_reproduccion")).intValue() + 1000;

            jdbcTemplate.update(
                "UPDATE usuarios.playlist_cancion SET orden_reproduccion = ? WHERE id_playlist = ? AND id_cancion = ?",
                ordenTemporal, idPlaylist, idActual
            );
            jdbcTemplate.update(
                "UPDATE usuarios.playlist_cancion SET orden_reproduccion = ? WHERE id_playlist = ? AND id_cancion = ?",
                ordenActual, idPlaylist, idVecina
            );
            jdbcTemplate.update(
                "UPDATE usuarios.playlist_cancion SET orden_reproduccion = ? WHERE id_playlist = ? AND id_cancion = ?",
                ordenVecina, idPlaylist, idActual
            );
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al reordenar playlist (Rollback aplicado): " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 10. SELECT usuarios.fn_tiene_suscripcion_activa
    public boolean tieneSuscripcionActiva(int idUsuario) {
        try {
            Boolean activa = jdbcTemplate.queryForObject(
                "SELECT usuarios.fn_tiene_suscripcion_activa(?)",
                Boolean.class, idUsuario
            );
            return Boolean.TRUE.equals(activa);
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al verificar suscripción: " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 11. SELECT facturacion.fn_fecha_proxima_suscripcion
    public Object fechaProximaSuscripcion(int idUsuario) {
        try {
            return jdbcTemplate.queryForObject(
                "SELECT facturacion.fn_fecha_proxima_suscripcion(?)",
                Object.class, idUsuario
            );
        } catch (DataAccessException ex) {
            return null;
        }
    }

    // 12. SELECT * FROM musica.fn_top_canciones_me_gusta (enriquecido con audio y portada)
    public List<Map<String, Object>> topCancionesMeGusta(int limite) {
        try {
            String sql = """
                SELECT f.id_cancion, f.nombre_cancion, f.artista AS nombre_artista, f.total_likes,
                       c.duracion_segundos, c.url_archivo, al.nombre_album, al.url_portada
                FROM musica.fn_top_canciones_me_gusta(?) f
                JOIN musica.cancion c ON f.id_cancion = c.id_cancion
                JOIN musica.album al ON c.id_album = al.id_album
                ORDER BY f.total_likes DESC, f.nombre_cancion ASC
                """;
            return jdbcTemplate.queryForList(sql, limite);
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al consultar top canciones: " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }

    // 13. SELECT * FROM musica.fn_catalogo_por_genero (enriquecido con audio y portada)
    public List<Map<String, Object>> catalogoPorGenero(int idGenero) {
        try {
            String sql = """
                SELECT f.id_cancion, f.nombre_cancion, f.artista AS nombre_artista,
                       f.album AS nombre_album, f.duracion_segundos,
                       c.url_archivo, al.url_portada
                FROM musica.fn_catalogo_por_genero(?) f
                JOIN musica.cancion c ON f.id_cancion = c.id_cancion
                JOIN musica.album al ON c.id_album = al.id_album
                """;
            return jdbcTemplate.queryForList(sql, idGenero);
        } catch (DataAccessException ex) {
            throw new RuntimeException("Error al filtrar por género: " + ex.getMostSpecificCause().getMessage(), ex);
        }
    }
}