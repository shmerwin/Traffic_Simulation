package traci;

/**
 * Opens a connection to SUMO. Replaced by a fake in tests.
 */
@FunctionalInterface
public interface TraciConnectionFactory {

    TraciConnection open(String sumoBinary, String configFile) throws Exception;

    /** Default factory: starts the SUMO binary and connects via TraaS. */
    static TraciConnectionFactory sumo() {
        return (sumoBinary, configFile) -> SumoTraciAdapter.start(sumoBinary, configFile, java.util.Map.of());
    }
}
