package pe.devfest.scam.auditor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Argos: agente auditor (Spring Boot + Spring AI) que se publica por A2A. */
@SpringBootApplication
public class AuditorApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuditorApplication.class, args);
    }
}
