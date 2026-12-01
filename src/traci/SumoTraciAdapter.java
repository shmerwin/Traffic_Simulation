package traci;

import de.tudresden.sumo.subscription.SubscribtionVariable;
import de.tudresden.sumo.subscription.VariableSubscription;
import de.tudresden.sumo.util.SumoCommand;
import it.polito.appeal.traci.SumoTraciConnection;

import java.io.IOException;
import java.util.Map;

/**
 * {@link TraciConnection} backed by the real TraaS client.
 */
public class SumoTraciAdapter implements TraciConnection {

    private final SumoTraciConnection conn;
    private final SubscriptionCache subscriptions = new SubscriptionCache();

    public SumoTraciAdapter(SumoTraciConnection conn) {
        this.conn = conn;
        conn.addObserver(subscriptions);
    }

    /**
     * Starts a SUMO process for the given configuration and connects to it.
     * @param sumoBinary name or path of the SUMO executable (e.g. "sumo")
     * @param configFile path to the .sumocfg file
     * @param options additional SUMO command line options (without leading dashes)
     */
    public static SumoTraciAdapter start(String sumoBinary, String configFile, Map<String, String> options) throws IOException {
        SumoTraciConnection conn = new SumoTraciConnection(sumoBinary, configFile);
        options.forEach(conn::addOption);
        conn.runServer();
        return new SumoTraciAdapter(conn);
    }

    /**
     * Answers from the values SUMO sent with the last time step if the variable is subscribed,
     * otherwise asks SUMO directly.
     */
    @Override
    public Object do_job_get(SumoCommand cmd) throws Exception {
        Object cached = subscriptions.lookup(cmd);
        return cached != null ? cached : conn.do_job_get(cmd);
    }

    @Override
    public void do_job_set(SumoCommand cmd) throws Exception {
        subscriptions.invalidate(cmd);
        conn.do_job_set(cmd);
    }

    @Override
    public void do_timestep() throws Exception {
        subscriptions.newStep();
        conn.do_timestep();
    }

    @Override
    public void subscribe(SubscribtionVariable domain, String objectId, int... variables) throws Exception {
        VariableSubscription subscription = new VariableSubscription(domain, 0, Double.MAX_VALUE, objectId);
        for (int variable : variables) {
            subscription.addCommand(variable);
        }
        conn.do_subscription(subscription);
    }

    @Override
    public void close() {
        conn.close();
    }

    @Override
    public boolean isClosed() {
        return conn.isClosed();
    }
}
