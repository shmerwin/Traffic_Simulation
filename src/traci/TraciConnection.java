package traci;

import de.tudresden.sumo.subscription.SubscribtionVariable;
import de.tudresden.sumo.util.SumoCommand;

/**
 * Minimal view of a TraCI connection to SUMO.
 * The method names intentionally mirror the TraaS {@code SumoTraciConnection} API,
 * so existing call sites only had to change the declared type. Having an interface here
 * lets the controller and the model wrappers be tested without a running SUMO instance.
 */
public interface TraciConnection {

    /** Sends a query command and returns the decoded result. */
    Object do_job_get(SumoCommand cmd) throws Exception;

    /** Sends a command that changes the simulation state. */
    void do_job_set(SumoCommand cmd) throws Exception;

    /** Advances the simulation by one step. */
    void do_timestep() throws Exception;

    /**
     * Asks SUMO to send these variables of the object with every time step, so reading them
     * afterwards needs no extra round trip. Optional: connections that do not support it ignore it,
     * and queries still work, only slower.
     */
    default void subscribe(SubscribtionVariable domain, String objectId, int... variables) throws Exception {
    }

    /** Closes the connection; SUMO terminates afterwards. */
    void close();

    boolean isClosed();
}
