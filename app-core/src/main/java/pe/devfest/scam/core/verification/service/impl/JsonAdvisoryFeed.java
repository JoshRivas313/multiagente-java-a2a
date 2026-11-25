package pe.devfest.scam.core.verification.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.type.TypeReference;

import jakarta.enterprise.context.ApplicationScoped;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.core.verification.model.AdvisoryEntry;
import pe.devfest.scam.core.verification.service.AdvisoryFeedPort;

/** Boletin de alertas local (sources/advisories.json). Es una fuente controlada de demostracion. */
@ApplicationScoped
public class JsonAdvisoryFeed implements AdvisoryFeedPort {

    record AdvisoryFile(String sourceName, List<AdvisoryEntry> entries) {
    }

    private final AdvisoryFile data;

    public JsonAdvisoryFeed() {
        try (InputStream in = getClass().getResourceAsStream("/sources/advisories.json")) {
            if (in == null) {
                throw new IllegalStateException("Falta sources/advisories.json");
            }
            this.data = Json.mapper().readValue(in, new TypeReference<AdvisoryFile>() {
            });
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer el boletin de alertas", e);
        }
    }

    @Override
    public Optional<AdvisoryEntry> findDomain(String registrableDomain) {
        return data.entries().stream()
                .filter(e -> "DOMAIN".equals(e.type()) && e.indicator().equalsIgnoreCase(registrableDomain))
                .findFirst();
    }

    @Override
    public String sourceName() {
        return data.sourceName();
    }
}
