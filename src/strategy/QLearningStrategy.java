package strategy;

import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Runs a Q-learning policy that was trained in Python ({@code rl/train_qlearning.py}).
 * <p>
 * Every traffic light uses the same table. During green, after the minimum green time and then every
 * decision interval, the light looks up its state and either keeps green or switches. After the maximum
 * green time it always switches. These rules mirror {@code rl/tls_control.py}.
 */
public class QLearningStrategy implements TrafficLightStrategy {

    public static final Path DEFAULT_POLICY = Path.of("rl", "policy", "qtable.csv");

    private final QLearningPolicy policy;
    private final PhaseTracker tracker = new PhaseTracker();
    private final Map<String, ControlledLanes> lanes = new HashMap<>();

    public QLearningStrategy(QLearningPolicy policy) {
        this.policy = policy;
    }

    /** Loads the policy file, by default {@code rl/policy/qtable.csv}. */
    public static QLearningStrategy fromFile(Path policyFile) {
        try {
            return new QLearningStrategy(QLearningPolicy.load(policyFile));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read RL policy " + policyFile
                    + " (train one with rl/train_qlearning.py)", e);
        }
    }

    @Override
    public String name() {
        return "rl";
    }

    @Override
    public void init(TraciConnection conn, Collection<TrafficLightWrapper> lights) throws Exception {
        for (TrafficLightWrapper tls : lights) {
            lanes.put(tls.getId(), ControlledLanes.load(conn, tls.getId()));
        }
    }

    @Override
    public void control(TraciConnection conn, Collection<TrafficLightWrapper> lights, double simTime) throws Exception {
        for (TrafficLightWrapper tls : lights) {
            tracker.update(tls, simTime);
            if (!tracker.inGreen(tls)) continue;

            long green = Math.round(tracker.timeInPhase(tls, simTime));
            if (green < policy.minGreen()) continue;
            if (green >= policy.maxGreen()) {
                tracker.switchPhase(tls, simTime);
                continue;
            }
            if ((green - (long) policy.minGreen()) % (long) policy.decisionInterval() != 0) continue;

            ControlledLanes controlled = lanes.get(tls.getId());
            String state = tls.getCurrentState();
            int greenQueue = ControlledLanes.halting(conn, controlled.greenLanes(state));
            int redQueue = ControlledLanes.halting(conn, controlled.redLanes(state));

            String key = policy.stateKey(tls.getCurrentPhase(), greenQueue, redQueue, green);
            if (policy.action(key) == QLearningPolicy.SWITCH) {
                tracker.switchPhase(tls, simTime);
            }
        }
    }
}
