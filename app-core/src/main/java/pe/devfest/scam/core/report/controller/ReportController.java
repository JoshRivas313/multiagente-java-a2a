package pe.devfest.scam.core.report.controller;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import pe.devfest.scam.core.report.dto.CaseReportResponse;
import pe.devfest.scam.core.report.dto.FindingDetailResponse;
import pe.devfest.scam.core.report.service.ReportService;

@Path("/api/cases/{caseId}")
@Produces(MediaType.APPLICATION_JSON)
public class ReportController {

    private final ReportService reports;

    @Inject
    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GET
    @Path("/report")
    public CaseReportResponse report(@PathParam("caseId") String caseId) {
        return CaseReportResponse.from(reports.build(caseId));
    }

    @GET
    @Path("/findings/{findingId}")
    public FindingDetailResponse finding(@PathParam("caseId") String caseId, @PathParam("findingId") String findingId) {
        return FindingDetailResponse.from(reports.finding(caseId, findingId));
    }
}
