package pe.devfest.scam.a2a.spring;

/** Convenciones comunes de los agentes Spring: el endpoint JSON-RPC (con streaming) cuelga de /rpc y la Agent Card lo anuncia. */
public final class A2aSupport {

    public static final String RPC_PATH = "/rpc";

    private A2aSupport() {
    }

    /** URL que debe publicar la Agent Card: la base publica del agente mas el endpoint JSON-RPC. */
    public static String rpcUrl(String publicUrl) {
        return publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) + RPC_PATH : publicUrl + RPC_PATH;
    }
}
