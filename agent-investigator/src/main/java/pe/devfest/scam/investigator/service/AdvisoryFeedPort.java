package pe.devfest.scam.investigator.service;

import java.util.Optional;

import pe.devfest.scam.investigator.model.AdvisoryEntry;

/** Fuente autorizada independiente: boletin de alertas. */
public interface AdvisoryFeedPort {

    Optional<AdvisoryEntry> findDomain(String registrableDomain);

    String sourceName();
}
