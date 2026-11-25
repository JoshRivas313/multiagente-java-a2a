package pe.devfest.scam.investigator.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import com.fasterxml.jackson.core.type.TypeReference;

import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.investigator.model.OrganizationRecord;
import pe.devfest.scam.investigator.service.OfficialRegistryPort;
import org.springframework.stereotype.Component;

/** Registro autorizado local (sources/official-registry.json). Es una fuente controlada de demostracion. */
@Component
public class JsonOfficialRegistry implements OfficialRegistryPort {

    record RegistryFile(String sourceName, List<OrganizationRecord> organizations) {
    }

    private final RegistryFile data;

    public JsonOfficialRegistry() {
        try (InputStream in = getClass().getResourceAsStream("/sources/official-registry.json")) {
            if (in == null) {
                throw new IllegalStateException("Falta sources/official-registry.json");
            }
            this.data = Json.mapper().readValue(in, new TypeReference<RegistryFile>() {
            });
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer el registro oficial", e);
        }
    }

    @Override
    public List<OrganizationRecord> organizations() {
        return data.organizations();
    }

    @Override
    public String sourceName() {
        return data.sourceName();
    }
}
