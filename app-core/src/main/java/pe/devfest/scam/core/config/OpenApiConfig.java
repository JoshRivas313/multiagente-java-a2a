package pe.devfest.scam.core.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Datos generales de la documentacion publicada en /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI rastroOpenApi() {
        return new OpenAPI().info(new Info().title("Rastro API").version("1.0")
                .description("Casos, evidencias e investigaciones de posibles estafas digitales con tres agentes A2A."));
    }
}
