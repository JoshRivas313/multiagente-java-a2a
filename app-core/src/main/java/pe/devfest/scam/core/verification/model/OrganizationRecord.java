package pe.devfest.scam.core.verification.model;

import java.util.List;

/** Organizacion del registro local de canales oficiales (datos ficticios de demostracion). */
public record OrganizationRecord(String name, List<String> aliases, List<String> officialDomains, List<String> officialSenders) {

    public boolean matchesName(String candidate) {
        if (candidate == null) {
            return false;
        }
        String c = candidate.trim().toLowerCase();
        if (c.isEmpty()) {
            return false;
        }
        if (name.toLowerCase().equals(c) || c.contains(name.toLowerCase())) {
            return true;
        }
        return aliases != null && aliases.stream().anyMatch(a -> c.contains(a.toLowerCase()));
    }
}
