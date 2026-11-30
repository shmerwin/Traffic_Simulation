package controller;

import model.TrafficLightWrapper;

import java.util.Collection;
import java.util.function.LongSupplier;

/**
 * The adaptive traffic light control used in auto mode.
 * Every traffic light keeps its phase for at least 5 s and at most 60 s. In between it switches early
 * when cars are waiting on red and nothing flows on green, or after 30 s when both sides have traffic.
 */
public class AdaptiveTrafficLightLogic {

    private final LongSupplier clock;

    public AdaptiveTrafficLightLogic() {
        this(System::currentTimeMillis);
    }

    /**
     * @param clock time source in milliseconds, compared against {@link TrafficLightWrapper#getLastSwitchTime()}
     */
    public AdaptiveTrafficLightLogic(LongSupplier clock) {
        this.clock = clock;
    }

    public void apply(Collection<TrafficLightWrapper> trafficLights) {
        long currentTime = clock.getAsLong();

        for (TrafficLightWrapper tls : trafficLights) {
            long timeInPhase = currentTime - tls.getLastSwitchTime();

            if (timeInPhase < 5000) continue;

            if (timeInPhase > 60000) {
                tls.nextPhase();
                continue;
            }

            int[] stats = tls.getPhaseAnalysis();
            int waitingOnRed = stats[0];
            int flowingOnGreen = stats[1];

            boolean shouldSwitch = false;

            if (flowingOnGreen > 0) {

                if (timeInPhase > 30000 && waitingOnRed > 0) {
                    shouldSwitch = true;
                }
            } else {

                if (waitingOnRed > 0) {
                    shouldSwitch = true;
                }
            }

            if (shouldSwitch) {
                tls.nextPhase();
            }
        }
    }
}
