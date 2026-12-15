package com.agenticai.accessrag.web;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void mapsValidationTo400() {
        var response = handler.badRequest(new IllegalArgumentException("email is required"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("error", "email is required");
    }

    @Test
    void mapsDatabaseFailuresTo503() {
        var response = handler.database(new DataAccessResourceFailureException("down"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("error", ApiExceptionHandler.DATABASE_UNREACHABLE);
    }

    @Test
    void mapsModelFailuresTo503() {
        var response = handler.model(new ModelCallException(new IllegalStateException("no key")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).containsEntry("error", ApiExceptionHandler.MODEL_UNAVAILABLE);
    }
}
