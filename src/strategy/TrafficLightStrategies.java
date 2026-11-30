package strategy;

import java.util.List;

/**
 * Creates strategies by the name used in batch configuration files.
 */
public final class TrafficLightStrategies {

    private TrafficLightStrategies() {
    }

    public static List<String> names() {
        return List.of("fixed", "adaptive");
    }

    public static TrafficLightStrategy create(String name) {
        return switch (name.trim().toLowerCase()) {
            case "fixed" -> new FixedTimeStrategy();
            case "adaptive" -> new AdaptiveStrategy();
            default -> throw new IllegalArgumentException("Unknown traffic light strategy '" + name + "'. Known: " + names());
        };
    }
}
