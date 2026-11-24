package pe.devfest.scam.core.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.sql.DataSource;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.flywaydb.core.Flyway;
import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/** Aplica las migraciones versionadas (db/migration) al arrancar. */
@ApplicationScoped
public class DatabaseMigration {

    private static final Logger LOG = Logger.getLogger(DatabaseMigration.class);

    private final DataSource dataSource;
    private final String jdbcUrl;

    @Inject
    public DatabaseMigration(DataSource dataSource, @ConfigProperty(name = "quarkus.datasource.jdbc.url") String jdbcUrl) {
        this.dataSource = dataSource;
        this.jdbcUrl = jdbcUrl;
    }

    void onStart(@Observes @Priority(1) StartupEvent event) throws IOException {
        // SQLite no crea directorios: se asegura que exista la carpeta del archivo .db
        String path = jdbcUrl.substring("jdbc:sqlite:".length());
        int q = path.indexOf('?');
        Path file = Path.of(q >= 0 ? path.substring(0, q) : path).toAbsolutePath();
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        var result = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        LOG.infof("Migraciones SQLite aplicadas: %d (version actual %s)", result.migrationsExecuted, result.targetSchemaVersion);
    }
}
