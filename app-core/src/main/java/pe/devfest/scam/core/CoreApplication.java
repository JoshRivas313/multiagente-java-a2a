package pe.devfest.scam.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

/** Rastro Core: API REST, SSE, coordinador de agentes A2A, SQLite y frontend estatico. */
@SpringBootApplication
@EntityScan("pe.devfest.scam.core")
public class CoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreApplication.class, args);
    }
}
