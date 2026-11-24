package pe.devfest.scam.core.investigation.repository.impl;

import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;

import pe.devfest.scam.contracts.Json;

/** Serializacion de listas pequenas a columnas JSON de SQLite. */
final class JsonColumns {

    private JsonColumns() {
    }

    static String write(Object value) {
        return value == null ? null : Json.write(value);
    }

    static <T> List<T> read(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return Json.mapper().readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Columna JSON corrupta", e);
        }
    }
}
