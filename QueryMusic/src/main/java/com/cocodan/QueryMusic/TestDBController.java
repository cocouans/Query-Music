package com.cocodan.QueryMusic;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestDBController {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @GetMapping("/api/test-db")
    public String probarConexion() {
        try {
            // Consulta la versión de PostgreSQL y cuenta tus estados de suscripción
            String version = jdbcTemplate.queryForObject("SELECT version()", String.class);
            Integer estados = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM facturacion.catalogo_suscripcion", Integer.class
            );
            return "¡Conexión exitosa a Supabase! Estados en catálogo: " + estados + " | " + version;
        } catch (Exception e) {
            return "Error de conexión: " + e.getMessage();
        }
    }
}
