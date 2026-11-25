package pe.devfest.scam.core.evidence.repository.impl;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.config.ScamConfig;
import pe.devfest.scam.core.evidence.repository.EvidenceFileStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Almacena evidencias en un directorio privado; solo acepta nombres generados por el servidor. */
@Component
public class FileSystemEvidenceFileStore implements EvidenceFileStore {

    private static final Pattern SERVER_NAME = Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(png|jpg|pdf|txt)$");

    private final Path base;

    @Autowired
    public FileSystemEvidenceFileStore(ScamConfig config) {
        this.base = Path.of(config.storage().directory()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(base);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo crear el directorio de evidencias", e);
        }
    }

    @Override
    public void store(String storedName, byte[] data) {
        try {
            Files.write(resolve(storedName), data);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la evidencia", e);
        }
    }

    @Override
    public byte[] read(String storedName) {
        try {
            return Files.readAllBytes(resolve(storedName));
        } catch (IOException e) {
            throw DomainException.notFound("No se encontro el archivo de la evidencia.");
        }
    }

    /** Proteccion contra path traversal: nombre con formato estricto y ruta final dentro del directorio base. */
    Path resolve(String storedName) {
        if (storedName == null || !SERVER_NAME.matcher(storedName).matches()) {
            throw DomainException.invalid("Nombre de archivo interno invalido.");
        }
        Path p = base.resolve(storedName).normalize();
        if (!p.startsWith(base)) {
            throw DomainException.invalid("Ruta de archivo invalida.");
        }
        return p;
    }

    @Override
    public void delete(String storedName) {
        try {
            Files.deleteIfExists(resolve(storedName));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo eliminar el archivo de la evidencia", e);
        }
    }
}
