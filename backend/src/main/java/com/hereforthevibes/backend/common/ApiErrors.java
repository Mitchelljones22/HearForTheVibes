package com.hereforthevibes.backend.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;

import java.util.LinkedHashMap;
import java.util.Map;

/** Builds error responses in the shape the frontend reads: { errors: { field: message } }. */
public final class ApiErrors {
    private ApiErrors() {
    }

    /** 400 with the first message for each invalid field. */
    public static ResponseEntity<Map<String, Object>> fromValidation(BindingResult bindingResult) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (var error : bindingResult.getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(Map.of("errors", errors));
    }

    public static ResponseEntity<Map<String, Object>> of(HttpStatus status, String field, String message) {
        return ResponseEntity.status(status).body(Map.of("errors", Map.of(field, message)));
    }
}
