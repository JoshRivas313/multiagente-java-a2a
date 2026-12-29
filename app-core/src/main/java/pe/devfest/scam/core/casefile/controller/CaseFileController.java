package pe.devfest.scam.core.casefile.controller;

import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.casefile.dto.CaseResponse;
import pe.devfest.scam.core.casefile.dto.CreateCaseRequest;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;

@RestController
@RequestMapping(path = "/api/cases", produces = MediaType.APPLICATION_JSON_VALUE)
public class CaseFileController {

    private final CaseFileService cases;

    @Autowired
    public CaseFileController(CaseFileService cases) {
        this.cases = cases;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CaseResponse> create(@RequestBody(required = false) CreateCaseRequest request) {
        if (request == null) {
            throw DomainException.invalid("Falta el cuerpo de la solicitud.");
        }
        CaseResponse response = CaseResponse.from(cases.create(request.title(), request.description()));
        return ResponseEntity.created(URI.create("/api/cases/" + response.id())).body(response);
    }

    /** Casos del mas reciente al mas antiguo. El total va en X-Total-Count para que el cliente sepa si hay mas paginas. */
    @GetMapping
    public ResponseEntity<List<CaseResponse>> list(@RequestParam(name = "limit", defaultValue = "30") int limit,
            @RequestParam(name = "offset", defaultValue = "0") int offset) {
        List<CaseResponse> page = cases.recent(limit, offset).stream().map(CaseResponse::from).toList();
        return ResponseEntity.ok().header("X-Total-Count", String.valueOf(cases.count())).body(page);
    }

    @GetMapping("/{id}")
    public CaseResponse get(@PathVariable("id") String id) {
        return CaseResponse.from(cases.get(id));
    }
}
