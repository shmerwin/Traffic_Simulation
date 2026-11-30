package strategy;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.objects.SumoStringList;
import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vehicle-actuated control, modelled on classic detector-based signals:
 * a virtual detector covers the last {@value #DETECTOR_RANGE_M} m before each stop line.
 * <ul>
 *     <li>a green phase lasts at least {@value #MIN_GREEN_S} s</li>
 *     <li>it is extended as long as a vehicle is on a detector of a green lane</li>
 *     <li>it ends when the green detectors are empty ("gap out") or after {@value #MAX_GREEN_S} s ("max out"),
 *         but only if somebody is waiting on red; otherwise green rests on the current phase</li>
 * </ul>
 */
public class ActuatedStrategy implements TrafficLightStrategy {

    static final double MIN_GREEN_S = 5;
    static final double MAX_GREEN_S = 60;
    static final double DETECTOR_RANGE_M = 30;

    private final PhaseTracker tracker = new PhaseTracker();
    private final Map<String, ControlledLanes> lanes = new HashMap<>();
    private final Map<String, Double> laneLength = new HashMap<>();

    @Override
    public String name() {
        return "actuated";
    }

    @Override
    public void init(TraciConnection conn, Collection<TrafficLightWrapper> lights) throws Exception {
        for (TrafficLightWrapper tls : lights) {
            ControlledLanes controlled = ControlledLanes.load(conn, tls.getId());
            lanes.put(tls.getId(), controlled);
            for (String lane : controlled.lanes()) {
                laneLength.put(lane, (double) conn.do_job_get(Lane.getLength(lane)));
            }
        }
    }

    @Override
    public void control(TraciConnection conn, Collection<TrafficLightWrapper> lights, double simTime) throws Exception {
        for (TrafficLightWrapper tls : lights) {
            tracker.update(tls, simTime);
            if (!tracker.inGreen(tls)) continue;

            double green = tracker.timeInPhase(tls, simTime);
            if (green < MIN_GREEN_S) continue;

            ControlledLanes controlled = lanes.get(tls.getId());
            String state = tls.getCurrentState();
            List<String> red = controlled.redLanes(state);
            boolean demandOnRed = ControlledLanes.halting(conn, red) > 0 || anyOnDetector(conn, red);
            if (!demandOnRed) continue;

            if (green >= MAX_GREEN_S || !anyOnDetector(conn, controlled.greenLanes(state))) {
                tracker.switchPhase(tls, simTime);
            }
        }
    }

    private boolean anyOnDetector(TraciConnection conn, Iterable<String> laneIds) throws Exception {
        for (String lane : laneIds) {
            double length = laneLength.getOrDefault(lane, 0.0);
            for (String vehicle : (SumoStringList) conn.do_job_get(Lane.getLastStepVehicleIDs(lane))) {
                double position = (double) conn.do_job_get(Vehicle.getLanePosition(vehicle));
                if (length - position <= DETECTOR_RANGE_M) return true;
            }
        }
        return false;
    }
}
