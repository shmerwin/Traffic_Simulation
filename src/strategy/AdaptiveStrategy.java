package strategy;

import controller.AdaptiveTrafficLightLogic;
import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.util.Collection;

/**
 * The adaptive logic from the GUI's auto mode, driven by simulation time instead of wall-clock time,
 * so a batch run gives the same result no matter how fast the machine is.
 */
public class AdaptiveStrategy implements TrafficLightStrategy {

    private volatile long simTimeMs = 0;
    private final AdaptiveTrafficLightLogic logic = new AdaptiveTrafficLightLogic(() -> simTimeMs);

    @Override
    public String name() {
        return "adaptive";
    }

    @Override
    public void init(TraciConnection conn, Collection<TrafficLightWrapper> lights) {
        for (TrafficLightWrapper tls : lights) {
            tls.setClock(() -> simTimeMs);
        }
    }

    @Override
    public void control(TraciConnection conn, Collection<TrafficLightWrapper> lights, double simTime) {
        simTimeMs = Math.round(simTime * 1000);
        logic.apply(lights);
    }
}
