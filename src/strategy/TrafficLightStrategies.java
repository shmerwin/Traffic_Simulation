package strategy;

import java.nio.file.Path;
import java.util.List;

/**
 * Creates strategies by the name used in batch configuration files.
 */
public final class TrafficLightStrategies {

    private TrafficLightStrategies() {
    }

    public static List<String> names() {
        return List.of("fixed", "actuated", "adaptive", "rl");
    }

    public static TrafficLightStrategy create(String name) {
        return create(name, QLearningStrategy.DEFAULT_POLICY);
    }

    /**
     * @param rlPolicy Q-table used by the "rl" strategy
     */
    public static TrafficLightStrategy create(String name, Path rlPolicy) {
        return switch (name.trim().toLowerCase()) {
            case "fixed" -> new FixedTimeStrategy();
            case "actuated" -> new ActuatedStrategy();
            case "adaptive" -> new AdaptiveStrategy();
            case "rl" -> QLearningStrategy.fromFile(rlPolicy);
            default -> throw new IllegalArgumentException("Unknown traffic light strategy '" + name + "'. Known: " + names());
        };
    }
}
