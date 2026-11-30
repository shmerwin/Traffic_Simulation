package strategy;

import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.util.Collection;

/**
 * Decides when the traffic lights switch. A strategy is called after every simulation step,
 * when the state of all {@link TrafficLightWrapper}s has just been refreshed.
 */
public interface TrafficLightStrategy {

    /** Short name used in configuration files and result tables. */
    String name();

    /**
     * Called once after the traffic lights were loaded and before the first step.
     */
    default void init(TraciConnection conn, Collection<TrafficLightWrapper> lights) throws Exception {
    }

    /**
     * Called after every simulation step.
     * @param simTime current simulation time in seconds
     */
    void control(TraciConnection conn, Collection<TrafficLightWrapper> lights, double simTime) throws Exception;
}
