package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.objects.SumoStringList;
import traci.TraciConnection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Closes roads, e.g. to simulate an accident, and opens them again.
 * <p>
 * A closed road only allows emergency vehicles ("authority"), so routing treats it as blocked.
 * All vehicles then plan their route again, so the ones that would have used the road take a detour.
 * The allowed vehicle classes from before are remembered and restored when the road is opened.
 * Must be called while holding the TraCI lock.
 */
public class RoadClosures {

    private static final Logger log = Logger.getLogger(RoadClosures.class.getName());
    static final List<String> EMERGENCY_ONLY = List.of("authority");

    // closed edge -> allowed classes of each of its lanes before closing
    private final Map<String, Map<String, List<String>>> closed = new ConcurrentHashMap<>();

    public void close(TraciConnection conn, String edgeId, List<String> laneIds, Collection<String> vehicleIds) throws Exception {
        if (closed.containsKey(edgeId) || laneIds.isEmpty()) return;
        Map<String, List<String>> before = new ConcurrentHashMap<>();
        for (String lane : laneIds) {
            before.put(lane, new ArrayList<>((SumoStringList) conn.do_job_get(Lane.getAllowed(lane))));
            conn.do_job_set(Lane.setAllowed(lane, new SumoStringList(EMERGENCY_ONLY)));
        }
        closed.put(edgeId, before);
        reroute(conn, vehicleIds);
        log.info("Closed road " + edgeId + " (" + laneIds.size() + " lanes)");
    }

    public void reopen(TraciConnection conn, String edgeId, Collection<String> vehicleIds) throws Exception {
        Map<String, List<String>> before = closed.remove(edgeId);
        if (before == null) return;
        for (Map.Entry<String, List<String>> lane : before.entrySet()) {
            // an empty list means "all vehicle classes allowed"
            conn.do_job_set(Lane.setAllowed(lane.getKey(), new SumoStringList(lane.getValue())));
        }
        reroute(conn, vehicleIds);
        log.info("Reopened road " + edgeId);
    }

    /** Forgets all closures (the connection they belonged to is gone). */
    public void clear() {
        closed.clear();
    }

    public boolean isClosed(String edgeId) {
        return closed.containsKey(edgeId);
    }

    public Set<String> getClosedEdges() {
        return Set.copyOf(closed.keySet());
    }

    /** Vehicles look for the fastest route again with the changed road network. */
    private static void reroute(TraciConnection conn, Collection<String> vehicleIds) {
        for (String id : vehicleIds) {
            try {
                conn.do_job_set(Vehicle.rerouteTraveltime(id));
            } catch (Exception e) {
                // vehicle may have left or cannot be rerouted (e.g. already on its last edge)
            }
        }
    }
}
