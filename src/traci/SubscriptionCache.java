package traci;

import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoPrimitive;
import de.tudresden.sumo.subscription.ResponseType;
import de.tudresden.sumo.subscription.SubscriptionObject;
import de.tudresden.sumo.util.Observable;
import de.tudresden.sumo.util.Observer;
import de.tudresden.sumo.util.SumoCommand;

import java.util.HashMap;
import java.util.Map;

/**
 * Holds the values SUMO sends for subscribed variables with every simulation step.
 * <p>
 * Without subscriptions every value costs one round trip to SUMO (e.g. four per vehicle and step).
 * With subscriptions SUMO puts all of them into the answer of the time step; this cache keeps them
 * for exactly one step, so a later query for the same variable is answered locally with the same value.
 */
public class SubscriptionCache implements Observer {

    private final Map<String, Object> values = new HashMap<>();

    /** Forgets the values of the previous step; called right before the next time step. */
    public synchronized void newStep() {
        values.clear();
    }

    @Override
    public synchronized void update(Observable observable, SubscriptionObject result) {
        if (result == null || result.status != 0) return; // status 0 = RTYPE_OK
        int command = queryCommand(result.response);
        if (command < 0) return;
        Object value = result.object instanceof SumoPrimitive primitive ? primitive.val : result.object;
        if (value != null) {
            values.put(key(command, result.variable, result.id), value);
        }
    }

    /**
     * The value for this query if it was delivered with the current step, otherwise null.
     */
    public synchronized Object lookup(SumoCommand query) {
        if (values.isEmpty() || query.raw.size() < 3) return null;
        return values.get(key(query.input1, query.input2, String.valueOf(query.raw.get(2))));
    }

    /**
     * A set command may change what the following queries return (e.g. the phase after setPhase),
     * so the cached values of that object are dropped and queried directly again.
     * Set commands use the id of the matching get command plus 0x20 (e.g. 0xc2 / 0xa2 for traffic lights).
     */
    public synchronized void invalidate(SumoCommand setCommand) {
        if (values.isEmpty() || setCommand.raw.size() < 3) return;
        String prefix = (setCommand.input1 - 0x20) + "/";
        String suffix = "/" + setCommand.raw.get(2);
        values.keySet().removeIf(k -> k.startsWith(prefix) && k.endsWith(suffix));
    }

    public synchronized int size() {
        return values.size();
    }

    private static String key(int command, int variable, String objectId) {
        return command + "/" + variable + "/" + objectId;
    }

    /** Maps the subscription response to the "get" command whose results it replaces. */
    private static int queryCommand(ResponseType response) {
        if (response == null) return -1;
        return switch (response) {
            case VEHICLE_VARIABLE -> Constants.CMD_GET_VEHICLE_VARIABLE;
            case LANE_VARIABLE -> Constants.CMD_GET_LANE_VARIABLE;
            case TL_VARIABLE -> Constants.CMD_GET_TL_VARIABLE;
            default -> -1;
        };
    }
}
