package pe.devfest.scam.core.common.model;

import java.util.UUID;

public final class Ids {

    private Ids() {
    }

    public static String newId() {
        return UUID.randomUUID().toString();
    }

    /** Prefijo corto y estable usado para componer identificadores de afirmaciones. */
    public static String shortOf(String id) {
        return id.length() <= 8 ? id : id.substring(0, 8);
    }
}
