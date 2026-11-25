package pe.devfest.scam.core.verification.tools;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.core.verification.model.OrganizationRecord;
import pe.devfest.scam.core.verification.service.OfficialRegistryPort;

/** Consulta al registro autorizado de canales oficiales. */
@ApplicationScoped
public class OfficialRegistryTool {

    private final OfficialRegistryPort registry;
    private final ToolRunner runner;

    @Inject
    public OfficialRegistryTool(OfficialRegistryPort registry, ToolRunner runner) {
        this.registry = registry;
        this.runner = runner;
    }

    public ToolResult<Optional<OrganizationRecord>> ownerOfDomain(String registrableDomain) {
        return runner.run("OfficialRegistryTool.ownerOfDomain", registrableDomain,
                () -> registry.organizations().stream()
                        .filter(o -> o.officialDomains().stream().anyMatch(d -> d.equalsIgnoreCase(registrableDomain)))
                        .findFirst(),
                o -> o.map(r -> "Dominio oficial de " + r.name()).orElse("No figura como dominio oficial"));
    }

    public ToolResult<List<OrganizationRecord>> organizationsNamed(List<String> names) {
        return runner.run("OfficialRegistryTool.organizationsNamed", String.join(", ", names),
                () -> registry.organizations().stream().filter(o -> names.stream().anyMatch(o::matchesName)).toList(),
                l -> l.isEmpty() ? "Organizacion desconocida para el registro" : l.size() + " organizacion(es) conocida(s)");
    }

    public ToolResult<Boolean> isOfficialSender(String sender, List<OrganizationRecord> organizations) {
        return runner.run("OfficialRegistryTool.isOfficialSender", sender,
                () -> organizations.stream().flatMap(o -> o.officialSenders().stream())
                        .anyMatch(s -> normalize(s).equals(normalize(sender))),
                b -> b ? "Remitente oficial" : "No coincide con remitentes oficiales");
    }

    public List<OrganizationRecord> allOrganizations() {
        return registry.organizations();
    }

    public String sourceName() {
        return registry.sourceName();
    }

    private static String normalize(String s) {
        return s.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
    }
}
