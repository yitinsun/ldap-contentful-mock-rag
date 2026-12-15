package com.agenticai.accessrag.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    public static final String DATABASE_UNREACHABLE = "A database is unreachable";
    public static final String MODEL_UNAVAILABLE = "The language model is unavailable";

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Map<String, String>> database(DataAccessException ex) {
        log.warn("Database call failed: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(503).body(Map.of("error", DATABASE_UNREACHABLE));
    }

    @ExceptionHandler(ModelCallException.class)
    ResponseEntity<Map<String, String>> model(ModelCallException ex) {
        return ResponseEntity.status(503).body(Map.of("error", MODEL_UNAVAILABLE));
    }
}
