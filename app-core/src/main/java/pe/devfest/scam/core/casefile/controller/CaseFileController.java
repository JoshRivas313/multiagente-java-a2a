package pe.devfest.scam.core.casefile.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<CaseResponse> list() {
        return cases.recent(30).stream().map(CaseResponse::from).toList();
    }

    @GetMapping("/{id}")
    public CaseResponse get(@PathVariable("id") String id) {
        return CaseResponse.from(cases.get(id));
    }
}
