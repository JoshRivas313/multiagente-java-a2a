package pe.devfest.scam.core;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;
import pe.devfest.scam.core.investigation.service.InvestigationCoordinator;
import pe.devfest.scam.core.support.ScriptedAgentGateway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Pruebas de los endpoints REST con REST Assured (el flujo de agentes usa el doble de prueba del gateway). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiRestTest {
    @org.springframework.boot.test.web.server.LocalServerPort int port;
    @org.junit.jupiter.api.BeforeEach void restAssuredPort() { io.restassured.RestAssured.port = port; }

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired ScriptedAgentGateway gateway;
    @Autowired InvestigationCoordinator coordinator;

    @BeforeEach
    @org.junit.jupiter.api.AfterEach
    void reset() {
        gateway.reset();
    }

    private String createCase() {
        return given().contentType(ContentType.JSON).body("{\"title\":\"Caso REST\",\"description\":\"d\"}")
                .post("/api/cases").then().statusCode(201).body("status", equalTo("OPEN")).extract().path("id");
    }

    @Test
    void createsAndFetchesCases() {
        String id = createCase();
        given().get("/api/cases/" + id).then().statusCode(200).body("title", equalTo("Caso REST")).body("id", equalTo(id));
        given().get("/api/cases").then().statusCode(200).body("id", org.hamcrest.Matchers.hasItem(id));
    }

    @Test
    void validatesCaseInput() {
        given().contentType(ContentType.JSON).body("{\"title\":\"  \",\"description\":\"\"}").post("/api/cases")
                .then().statusCode(400).body("message", containsString("titulo"));
        given().contentType(ContentType.JSON).body("{\"title\":\"" + "x".repeat(200) + "\"}").post("/api/cases").then().statusCode(400);
        given().get("/api/cases/no-existe").then().statusCode(404).body("error", equalTo("request_error"));
    }

    @Test
    void acceptsRealImagesAndStoresThemWithServerGeneratedNames() {
        String id = createCase();
        given().multiPart("file", "../../captura de pantalla.png", PNG, "image/png").post("/api/cases/" + id + "/evidences")
                .then().statusCode(201)
                .body("kind", equalTo("IMAGE")).body("mimeType", equalTo("image/png"))
                .body("name", equalTo("captura de pantalla.png"))      // ruta eliminada del nombre visible
                .body("extractionStatus", equalTo("PENDING")).body("sha256", notNullValue());
        given().get("/api/cases/" + id + "/evidences").then().statusCode(200).body("", hasSize(1));
    }

    @Test
    void rejectsDisguisedAndOversizedFiles() {
        String id = createCase();
        byte[] exe = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};
        given().multiPart("file", "foto.png", exe, "image/png").post("/api/cases/" + id + "/evidences")
                .then().statusCode(415).body("message", containsString("no admitido"));
        byte[] big = new byte[9 * 1024 * 1024];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        given().multiPart("file", "grande.png", big, "image/png").post("/api/cases/" + id + "/evidences").then().statusCode(413);
        given().multiPart("file", "vacio.png", new byte[0], "image/png").post("/api/cases/" + id + "/evidences").then().statusCode(400);
        given().get("/api/cases/" + id + "/evidences").then().body("", empty());
    }

    @Test
    void addsTextEvidenceAndValidatesIt() {
        String id = createCase();
        given().contentType(ContentType.JSON).body("{\"text\":\"Hola https://x.example\"}").post("/api/cases/" + id + "/evidences/text")
                .then().statusCode(201).body("kind", equalTo("TEXT")).body("textPreview", containsString("https://x.example"));
        given().contentType(ContentType.JSON).body("{\"text\":\"   \"}").post("/api/cases/" + id + "/evidences/text").then().statusCode(400);
        given().contentType(ContentType.JSON).body("{\"text\":\"" + "a".repeat(20001) + "\"}").post("/api/cases/" + id + "/evidences/text")
                .then().statusCode(413);
    }

    @Test
    void servesEvidencePreviewWithRestrictiveHeaders() {
        String id = createCase();
        String evId = given().multiPart("file", "a.png", PNG, "image/png").post("/api/cases/" + id + "/evidences").then().extract().path("id");
        given().get("/api/cases/" + id + "/evidences/" + evId + "/content").then().statusCode(200)
                .contentType("image/png")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", containsString("sandbox"));
        given().get("/api/cases/otro-caso/evidences/" + evId + "/content").then().statusCode(404);
    }

    @Test
    void demoEvidenceGoesThroughTheSameValidation() {
        String id = createCase();
        given().get("/api/cases/" + id + "/evidences/demo").then().statusCode(200).body("key", org.hamcrest.Matchers.hasItems("sms-banco", "aviso-oficial"));
        given().post("/api/cases/" + id + "/evidences/demo/sms-banco").then().statusCode(201).body("kind", equalTo("IMAGE"));
        given().post("/api/cases/" + id + "/evidences/demo/../../etc/passwd").then().statusCode(404);
        given().post("/api/cases/" + id + "/evidences/demo/inexistente").then().statusCode(404);
    }

    @Test
    void securityHeadersArePresentOnApiResponses() {
        given().get("/api/cases").then().header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", containsString("default-src 'self'")).header("X-Frame-Options", "DENY");
    }

    @Test
    void cannotInvestigateWithoutEvidence() {
        String id = createCase();
        given().post("/api/cases/" + id + "/investigations").then().statusCode(400).body("message", containsString("evidencia"));
    }

    @Test
    void runsInvestigationAndExposesConsolidatedReport() throws Exception {
        String id = createCase();
        given().contentType(ContentType.JSON).body("{\"text\":\"Valida en https://sospechoso.example/login\"}")
                .post("/api/cases/" + id + "/evidences/text").then().statusCode(201);

        given().post("/api/cases/" + id + "/investigations").then().statusCode(202).body("status", equalTo("RUNNING"));
        coordinator.awaitIdle(id, 60_000);

        given().get("/api/cases/" + id + "/report").then().statusCode(200)
                .body("caseFile.status", equalTo("COMPLETED"))
                .body("latest.verdict", equalTo("ACCEPTED"))
                .body("latest.overallRisk", equalTo("HIGH"))
                .body("findings", hasSize(1))
                .body("findings[0].status", equalTo("REFUTED"))
                .body("history", hasSize(2))
                .body("tasks", hasSize(5))
                .body("recommendations", not(empty()))
                .body("graph.nodes", not(empty()));
        String findingId = given().get("/api/cases/" + id + "/report").path("findings[0].id");
        given().get("/api/cases/" + id + "/findings/" + findingId).then().statusCode(200)
                .body("versions", hasSize(2)).body("finding.limitations", not(empty())).body("evidence.kind", equalTo("TEXT"));
        given().get("/api/cases/" + id + "/findings/inexistente").then().statusCode(404);
        given().get("/api/cases/" + id + "/tasks").then().statusCode(200).body("", hasSize(5));
        given().get("/api/cases/" + id + "/events/history").then().statusCode(200).body("type", org.hamcrest.Matchers.hasItem("FINDING"));
    }

    @Test
    void agentDirectoryReflectsAvailability() {
        given().get("/api/agents").then().statusCode(200).body("", hasSize(3)).body("[0].available", equalTo(true));
        gateway.visualDown = true;
        given().get("/api/agents").then().statusCode(200).body("[0].available", equalTo(false)).body("[0].error", equalTo("caido"));
    }

    @Test
    void servesTheFrontendFromQuarkus() {
        given().get("/").then().statusCode(200).contentType(containsString("text/html"))
                .body(containsString("Rastro")).body(containsString("/assets/app.css")).body(not(containsString("cytoscape")));
        given().get("/assets/app.css").then().statusCode(200).body(containsString("--c-bg"));
        given().get("/assets/js/main.js").then().statusCode(200);
        given().get("/").then().header("Content-Security-Policy", containsString("script-src 'self'"));
    }

    @Test
    void themeTokensMatchTheRequestedPalette() {
        String css = new String(given().get("/assets/app.css").asByteArray(), StandardCharsets.UTF_8);
        // Modo oscuro: #0B1220 fondo, #111D30 superficie, #182942 secundaria, #60A5FA azul, #F1F6FF texto
        for (String token : new String[] {"11 18 32", "17 29 48", "24 41 66", "96 165 250", "241 246 255",
                // Modo claro: #F5F8FD, #FFFFFF, #EAF1FB, #2563EB, #15243B
                "245 248 253", "255 255 255", "234 241 251", "37 99 235", "21 36 59"}) {
            org.assertj.core.api.Assertions.assertThat(css).as("token " + token).contains(token);
        }
        org.assertj.core.api.Assertions.assertThat(css).contains("prefers-color-scheme:dark").contains("prefers-reduced-motion");
    }

    @Test
    void rejectsASecondEvidenceInTheSameCase() {
        String id = createCase();
        given().contentType(ContentType.JSON).body("{\"text\":\"Primero https://uno.example/a\"}").post("/api/cases/" + id + "/evidences/text").then().statusCode(201);
        given().contentType(ContentType.JSON).body("{\"text\":\"Segundo https://dos.example/b\"}").post("/api/cases/" + id + "/evidences/text")
                .then().statusCode(409).body("message", containsString("una sola evidencia"));
        given().multiPart("file", "otra.png", PNG, "image/png").post("/api/cases/" + id + "/evidences").then().statusCode(409);
        given().get("/api/cases/" + id + "/evidences").then().body("", hasSize(1));
    }
}
