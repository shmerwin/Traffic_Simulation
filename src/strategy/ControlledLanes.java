package strategy;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.objects.SumoStringList;
import traci.TraciConnection;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The incoming lanes of one traffic light and which of them currently have green.
 * SUMO reports one entry per signal (link), so a lane with several turning directions appears several times.
 * A lane counts as green if at least one of its signals is green.
 */
public class ControlledLanes {

    private final List<String> linkLanes;
    private final List<String> lanes;

    public ControlledLanes(List<String> linkLanes) {
        this.linkLanes = List.copyOf(linkLanes);
        this.lanes = List.copyOf(new LinkedHashSet<>(linkLanes));
    }

    public static ControlledLanes load(TraciConnection conn, String tlsId) throws Exception {
        return new ControlledLanes((SumoStringList) conn.do_job_get(Trafficlight.getControlledLanes(tlsId)));
    }

    /** Distinct incoming lanes in signal order. */
    public List<String> lanes() {
        return lanes;
    }

    public Set<String> greenLanes(String state) {
        Set<String> green = new LinkedHashSet<>();
        for (int i = 0; i < linkLanes.size() && i < state.length(); i++) {
            char c = state.charAt(i);
            if (c == 'g' || c == 'G') green.add(linkLanes.get(i));
        }
        return green;
    }

    public List<String> redLanes(String state) {
        Set<String> green = greenLanes(state);
        List<String> red = new ArrayList<>();
        for (String lane : lanes) {
            if (!green.contains(lane)) red.add(lane);
        }
        return red;
    }

    /** Sum of halting vehicles (speed below 0.1 m/s) on the given lanes. */
    public static int halting(TraciConnection conn, Iterable<String> lanes) throws Exception {
        int sum = 0;
        for (String lane : lanes) {
            sum += (int) conn.do_job_get(Lane.getLastStepHaltingNumber(lane));
        }
        return sum;
    }
}
