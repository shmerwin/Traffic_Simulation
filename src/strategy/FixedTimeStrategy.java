package strategy;

import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.util.Collection;

/**
 * Baseline: keeps the static signal program from the SUMO network (fixed cycle and green times).
 */
public class FixedTimeStrategy implements TrafficLightStrategy {

    @Override
    public String name() {
        return "fixed";
    }

    @Override
    public void control(TraciConnection conn, Collection<TrafficLightWrapper> lights, double simTime) {
        // nothing to do, SUMO runs the program from the net file
    }
}
