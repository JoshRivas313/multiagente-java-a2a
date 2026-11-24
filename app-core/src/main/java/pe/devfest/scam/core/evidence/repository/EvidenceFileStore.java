package pe.devfest.scam.core.evidence.repository;

/** Puerto de almacenamiento de archivos de evidencia (fuera del directorio publico). */
public interface EvidenceFileStore {

    void store(String storedName, byte[] data);

    byte[] read(String storedName);

    /** Elimina el archivo si existe (no falla si ya no esta). */
    void delete(String storedName);
}
