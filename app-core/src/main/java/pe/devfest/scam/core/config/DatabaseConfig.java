package pe.devfest.scam.core.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.zaxxer.hikari.HikariDataSource;

/**
 * SQLite no crea directorios: se asegura que exista la carpeta del archivo .db antes de abrir la primera conexion. Las migraciones
 * (db/migration) las aplica Flyway al arrancar, antes de que JPA se inicialice.
 */
@Configuration
public class DatabaseConfig {

    private static final String PREFIX = "jdbc:sqlite:";

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(DataSourceProperties properties) throws IOException {
        String url = properties.determineUrl();
        if (url != null && url.startsWith(PREFIX)) {
            String path = url.substring(PREFIX.length());
            int q = path.indexOf('?');
            Path file = Path.of(q >= 0 ? path.substring(0, q) : path).toAbsolutePath();
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
        }
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }
}
