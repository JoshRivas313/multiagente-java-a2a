package pe.devfest.scam.core.verification.service;

import java.util.Optional;

import pe.devfest.scam.core.verification.model.AdvisoryEntry;

/** Fuente autorizada independiente: boletin de alertas. */
public interface AdvisoryFeedPort {

    Optional<AdvisoryEntry> findDomain(String registrableDomain);

    String sourceName();
}
