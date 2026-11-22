package com.cocodan.QueryMusic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@Service
public class ImportadorMusicaService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public String importarPorArtista(String busqueda, int limite) {
        try {
            String query = URLEncoder.encode(busqueda, StandardCharsets.UTF_8);

            // 1. Buscar el ID y nombre oficial del artista
            String urlArtista = "https://itunes.apple.com/search?term=" + query + "&entity=musicArtist&limit=1";
            JsonNode rootArtista = objectMapper.readTree(restTemplate.getForObject(urlArtista, String.class));
            JsonNode resultadosArtista = rootArtista.path("results");

            if (resultadosArtista.isEmpty()) {
                return "No se encontró al artista: " + busqueda;
            }

            long artistId = resultadosArtista.get(0).path("artistId").asLong();
            String nombreArtistaOficial = resultadosArtista.get(0).path("artistName").asText(busqueda);

            // Insertar o recuperar al artista una sola vez
            Integer idArtista = obtenerOInsertarArtista(nombreArtistaOficial);

            // 2. Traer TODOS los álbumes del artista (hasta 200 álbumes)
            String urlAlbumes = "https://itunes.apple.com/lookup?id=" + artistId + "&entity=album&limit=200";
            JsonNode rootAlbumes = objectMapper.readTree(restTemplate.getForObject(urlAlbumes, String.class));
            JsonNode listaAlbumes = rootAlbumes.path("results");

            int insertadas = 0;
            int albumesProcesados = 0;

            // 3. Por cada álbum, traer todas sus canciones
            for (JsonNode albumNode : listaAlbumes) {
                if (!"collection".equals(albumNode.path("wrapperType").asText())) {
                    continue;
                }

                long albumId = albumNode.path("collectionId").asLong();
                albumesProcesados++;

                try {
                    String urlCanciones = "https://itunes.apple.com/lookup?id=" + albumId + "&entity=song&limit=200";
                    JsonNode rootCanciones = objectMapper.readTree(restTemplate.getForObject(urlCanciones, String.class));
                    JsonNode results = rootCanciones.path("results");

                    for (JsonNode item : results) {
                        if (!"track".equals(item.path("wrapperType").asText())) {
                            continue;
                        }

                        String nombreAlbum = item.path("collectionName").asText(null);
                        String nombreCancion = item.path("trackName").asText(null);
                        String urlArchivo = item.path("previewUrl").asText(null);
                        String nombreGenero = item.path("primaryGenreName").asText("Desconocido");

                        if (nombreAlbum == null || nombreCancion == null || urlArchivo == null) {
                            continue;
                        }

                        String urlPortada = item.path("artworkUrl100").asText("").replace("100x100bb", "600x600bb");
                        int duracionSegundos = item.path("trackTimeMillis").asInt(30000) / 1000;

                        String releaseDate = item.path("releaseDate").asText("2024");
                        int anioLanzamiento = 2024;
                        if (releaseDate.length() >= 4) {
                            try {
                                anioLanzamiento = Integer.parseInt(releaseDate.substring(0, 4));
                            } catch (NumberFormatException ignored) {}
                        }

                        // Insertar o recuperar sin quemar secuencias SERIAL
                        Integer idAlbum = obtenerOInsertarAlbum(nombreAlbum, anioLanzamiento, urlPortada, idArtista);
                        Integer idCancion = obtenerOInsertarCancion(nombreCancion, duracionSegundos, urlArchivo, idAlbum);
                        Integer idGenero = obtenerOInsertarGenero(nombreGenero);

                        // Relación Canción - Género
                        int filas = jdbcTemplate.update(
                            "INSERT INTO musica.cancion_genero (id_genero, id_cancion) VALUES (?, ?) " +
                            "ON CONFLICT (id_genero, id_cancion) DO NOTHING",
                            idGenero, idCancion
                        );
                        if (filas > 0) {
                            registrarSql(String.format(
                                "INSERT INTO musica.cancion_genero (id_genero, id_cancion) VALUES (%d, %d)",
                                idGenero, idCancion
                            ));
                        }

                        insertadas++;
                    }

                    Thread.sleep(500);

                } catch (Exception e) {
                    System.out.println("Error en álbum " + albumId + ": " + e.getMessage());
                }
            }

            return "Listo: se procesaron " + albumesProcesados + " álbumes y " + insertadas + " canciones para '" + nombreArtistaOficial + "'.";

        } catch (Exception e) {
            return "Error al importar discografía: " + e.getMessage();
        }
    }

    private Integer obtenerOInsertarArtista(String nombreArtista) {
        var lista = jdbcTemplate.queryForList(
            "SELECT id_artista FROM musica.artista WHERE nombre_artista = ?",
            Integer.class, nombreArtista
        );
        if (!lista.isEmpty()) return lista.get(0);

        Integer id = jdbcTemplate.queryForObject(
            "INSERT INTO musica.artista (nombre_artista) VALUES (?) RETURNING id_artista",
            Integer.class, nombreArtista
        );
        registrarSql(String.format(
            "INSERT INTO musica.artista (nombre_artista) VALUES ('%s')",
            esc(nombreArtista)
        ));
        return id;
    }

    private Integer obtenerOInsertarAlbum(String nombreAlbum, int anioLanzamiento, String urlPortada, Integer idArtista) {
        var lista = jdbcTemplate.queryForList(
            "SELECT id_album FROM musica.album WHERE nombre_album = ? AND id_artista = ?",
            Integer.class, nombreAlbum, idArtista
        );
        if (!lista.isEmpty()) return lista.get(0);

        Integer id = jdbcTemplate.queryForObject(
            "INSERT INTO musica.album (nombre_album, anio_lanzamiento, url_portada, id_artista) VALUES (?, ?, ?, ?) RETURNING id_album",
            Integer.class, nombreAlbum, anioLanzamiento, urlPortada, idArtista
        );
        registrarSql(String.format(
            "INSERT INTO musica.album (nombre_album, anio_lanzamiento, url_portada, id_artista) VALUES ('%s', %d, '%s', %d)",
            esc(nombreAlbum), anioLanzamiento, esc(urlPortada), idArtista
        ));
        return id;
    }

    private Integer obtenerOInsertarCancion(String nombreCancion, int duracionSegundos, String urlArchivo, Integer idAlbum) {
        var lista = jdbcTemplate.queryForList(
            "SELECT id_cancion FROM musica.cancion WHERE nombre_cancion = ? AND id_album = ?",
            Integer.class, nombreCancion, idAlbum
        );
        if (!lista.isEmpty()) return lista.get(0);

        Integer id = jdbcTemplate.queryForObject(
            "INSERT INTO musica.cancion (nombre_cancion, duracion_segundos, url_archivo, id_album) VALUES (?, ?, ?, ?) RETURNING id_cancion",
            Integer.class, nombreCancion, duracionSegundos, urlArchivo, idAlbum
        );
        registrarSql(String.format(
            "INSERT INTO musica.cancion (nombre_cancion, duracion_segundos, url_archivo, id_album) VALUES ('%s', %d, '%s', %d)",
            esc(nombreCancion), duracionSegundos, esc(urlArchivo), idAlbum
        ));
        return id;
    }

    private Integer obtenerOInsertarGenero(String nombreGenero) {
        var lista = jdbcTemplate.queryForList(
            "SELECT id_genero FROM musica.genero WHERE nombre_genero = ?",
            Integer.class, nombreGenero
        );
        if (!lista.isEmpty()) return lista.get(0);

        Integer id = jdbcTemplate.queryForObject(
            "INSERT INTO musica.genero (nombre_genero) VALUES (?) RETURNING id_genero",
            Integer.class, nombreGenero
        );
        registrarSql(String.format(
            "INSERT INTO musica.genero (nombre_genero) VALUES ('%s')",
            esc(nombreGenero)
        ));
        return id;
    }

    private void registrarSql(String sql) {
        try {
            Files.writeString(
                Path.of("historial_inserts.txt"),
                sql + ";\n",
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND
            );
        } catch (Exception ignored) {}
    }

    private String esc(String texto) {
        return texto == null ? "" : texto.replace("'", "''");
    }
}