package pe.devfest.scam.investigator.service;

import java.util.List;

import pe.devfest.scam.investigator.model.OrganizationRecord;

/** Fuente autorizada: registro de canales oficiales. */
public interface OfficialRegistryPort {

    List<OrganizationRecord> organizations();

    String sourceName();
}
