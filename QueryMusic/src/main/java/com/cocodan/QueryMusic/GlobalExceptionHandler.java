package com.cocodan.QueryMusic;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;
import java.util.Map;

/**
 * Captura limpia de errores de PostgreSQL. Traduce el SQLState a un HTTP
 * status y devuelve el mensaje de la regla de BD (RAISE EXCEPTION).
 * No interfiere con el rollback: las transacciones ya se revirtieron en
 * @Transactional antes de llegar aquí.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, Object>> handleDataAccess(DataAccessException ex) {
        return build(ex.getMostSpecificCause());
    }

    // Servicios que envuelven DataAccessException en RuntimeException
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root instanceof SQLException) {
            return build(root);
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Error interno del servidor"));
    }

    private ResponseEntity<Map<String, Object>> build(Throwable cause) {
        String sqlState = (cause instanceof SQLException s) ? s.getSQLState() : null;
        HttpStatus status = switch (sqlState == null ? "" : sqlState) {
            case "P0001" -> HttpStatus.UNPROCESSABLE_ENTITY; // RAISE EXCEPTION (triggers/procedimientos)
            case "23505", "23503" -> HttpStatus.CONFLICT;    // UNIQUE / FK
            case "23502", "23514" -> HttpStatus.BAD_REQUEST; // NOT NULL / CHECK
            case "42501" -> HttpStatus.FORBIDDEN;            // permisos insuficientes (RBAC)
            case "40001", "40P01" -> HttpStatus.CONFLICT;    // serialización / deadlock
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(Map.of(
                "error", cause.getMessage(),
                "sqlState", sqlState == null ? "N/A" : sqlState));
    }
}
