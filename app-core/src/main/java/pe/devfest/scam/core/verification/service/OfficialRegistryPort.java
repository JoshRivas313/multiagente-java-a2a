package pe.devfest.scam.core.verification.service;

import java.util.List;

import pe.devfest.scam.core.verification.model.OrganizationRecord;

/** Fuente autorizada: registro de canales oficiales. */
public interface OfficialRegistryPort {

    List<OrganizationRecord> organizations();

    String sourceName();
}
