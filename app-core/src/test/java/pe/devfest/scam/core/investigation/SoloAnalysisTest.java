package pe.devfest.scam.core.investigation;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;
import pe.devfest.scam.core.support.ScriptedSoloModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** El analisis de "una IA sola" no crea investigaciones ni toca el caso; el modelo se sustituye por un doble de prueba. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SoloAnalysisTest {
    @org.springframework.boot.test.web.server.LocalServerPort int port;
    @org.junit.jupiter.api.BeforeEach void restAssuredPort() { io.restassured.RestAssured.port = port; }

    @Autowired ScriptedSoloModel model;

    @BeforeEach
    @AfterEach
    void reset() {
        model.reset();
    }

    private String caseWithText(boolean withEvidence) {
        String id = given().contentType(ContentType.JSON).body("{\"title\":\"Caso solo\",\"description\":\"d\"}")
                .post("/api/cases").then().statusCode(201).extract().path("id");
        if (withEvidence) {
            given().contentType(ContentType.JSON).body("{\"text\":\"Banco Andino: ingresa a http://bancoandino-validar.com\"}")
                    .post("/api/cases/" + id + "/evidences/text").then().statusCode(201);
        }
        return id;
    }

    @Test
    void analysesTheEvidenceWithASingleModelCallAndKeepsTheLastResult() {
        String id = caseWithText(true);
        given().get("/api/cases/" + id + "/solo-analysis").then().statusCode(204);

        given().post("/api/cases/" + id + "/solo-analysis").then().statusCode(200)
                .body("risk", equalTo("MEDIUM")).body("model", equalTo("modelo-de-prueba")).body("reasons", hasSize(2))
                .body("method", containsString("Una sola llamada")).body("durationMs", org.hamcrest.Matchers.greaterThanOrEqualTo(0));

        assertThat(model.calls.get()).isEqualTo(1);
        assertThat(model.lastInput.text()).contains("bancoandino-validar.com");
        given().get("/api/cases/" + id + "/solo-analysis").then().statusCode(200).body("risk", equalTo("MEDIUM"));
        // no es una investigacion: el caso sigue abierto y sin ejecuciones
        given().get("/api/cases/" + id).then().body("status", equalTo("OPEN"));
        given().get("/api/cases/" + id + "/report").then().body("investigations", hasSize(0));
    }

    @Test
    void requiresEvidenceAndAnExistingCase() {
        given().post("/api/cases/" + caseWithText(false) + "/solo-analysis").then().statusCode(400).body("message", containsString("evidencia"));
        given().post("/api/cases/no-existe/solo-analysis").then().statusCode(404);
        assertThat(model.calls.get()).isZero();
    }

    @Test
    void reportsAnUnavailableModelHonestlyAndStoresNothing() {
        String id = caseWithText(true);
        model.down = true;
        given().post("/api/cases/" + id + "/solo-analysis").then().statusCode(502).body("message", containsString("Ollama"));
        given().get("/api/cases/" + id + "/solo-analysis").then().statusCode(204);
    }
}
