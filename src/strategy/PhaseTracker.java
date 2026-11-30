package strategy;

import model.TrafficLightWrapper;

import java.util.HashMap;
import java.util.Map;

/**
 * Helper for strategies that decide themselves when a green phase ends.
 * <p>
 * When a traffic light enters a green phase, its remaining duration is set very high, so SUMO does not
 * end it on its own. The strategy ends it with {@link #switchPhase}, which moves on to the following
 * (yellow) phase; SUMO runs the yellow phase with its normal duration and then enters the next green.
 * <p>
 * The Python training code in {@code rl/tls_control.py} implements exactly the same rules.
 */
public class PhaseTracker {

    /** Remaining duration set on green phases, effectively "until the strategy switches". */
    static final double HOLD_SECONDS = 100_000;

    private final Map<String, Integer> phase = new HashMap<>();
    private final Map<String, Double> phaseStart = new HashMap<>();

    /**
     * Must be called once per step for every traffic light, after its data was refreshed.
     */
    public void update(TrafficLightWrapper tls, double simTime) {
        Integer last = phase.get(tls.getId());
        int current = tls.getCurrentPhase();
        if (last == null || last != current) {
            phase.put(tls.getId(), current);
            phaseStart.put(tls.getId(), simTime);
            if (isGreen(tls.getCurrentState())) {
                tls.setPhaseDuration(HOLD_SECONDS);
            }
        }
    }

    public boolean inGreen(TrafficLightWrapper tls) {
        return isGreen(tls.getCurrentState());
    }

    /** Seconds since the current phase started. */
    public double timeInPhase(TrafficLightWrapper tls, double simTime) {
        return simTime - phaseStart.getOrDefault(tls.getId(), simTime);
    }

    /** Ends the current phase now. */
    public void switchPhase(TrafficLightWrapper tls, double simTime) {
        tls.nextPhase();
        phase.put(tls.getId(), tls.getCurrentPhase());
        phaseStart.put(tls.getId(), simTime);
    }

    /**
     * A phase is a green phase if at least one signal is green and none is yellow.
     */
    static boolean isGreen(String state) {
        if (state == null || state.isEmpty()) return false;
        boolean anyGreen = false;
        for (char c : state.toCharArray()) {
            if (c == 'y' || c == 'Y') return false;
            if (c == 'g' || c == 'G') anyGreen = true;
        }
        return anyGreen;
    }
}
