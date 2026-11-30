package batch;

import strategy.TrafficLightStrategies;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Command line entry point for headless runs:
 * <pre>
 * java -jar TrafficSimulation.jar --batch scenarios/intersection.properties [key=value ...]
 * </pre>
 */
public final class BatchMain {

    private BatchMain() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || args[0].equals("--help")) {
            System.out.println("usage: --batch <scenario.properties> [key=value ...]");
            System.out.println("keys: map, duration, scale, seeds, strategies (" + TrafficLightStrategies.names() + "), output, sumo, rl.policy");
            return;
        }
        // keep the console readable; warnings and errors are still shown
        Logger.getLogger("").setLevel(Level.WARNING);

        BatchConfig config = BatchConfig.load(Path.of(args[0]), Arrays.asList(args).subList(1, args.length));
        System.out.printf(Locale.US, "Running %d simulation(s) of %s (%d s, scale %.2f)%n",
                config.runCount(), config.map(), config.durationSeconds(), config.scale());

        Path rlPolicy = Path.of(config.properties().getProperty("rl.policy", "rl/policy/qtable.csv").trim());
        List<RunResult> results = new BatchRunner(name -> TrafficLightStrategies.create(name, rlPolicy)).runAll(config);
        ResultWriter.write(config.output(), results);

        printSummary(results);
        System.out.println("Results written to " + config.output());
    }

    /**
     * Mean values per strategy over all seeds.
     */
    static void printSummary(List<RunResult> results) {
        Map<String, List<RunResult>> byStrategy = new LinkedHashMap<>();
        for (RunResult r : results) {
            byStrategy.computeIfAbsent(r.strategy(), k -> new ArrayList<>()).add(r);
        }
        System.out.printf("%n%-10s %6s %12s %12s %12s %10s%n", "strategy", "runs", "waiting[s]", "travel[s]", "veh/h", "stops");
        for (Map.Entry<String, List<RunResult>> e : byStrategy.entrySet()) {
            List<RunResult> runs = e.getValue();
            System.out.printf(Locale.US, "%-10s %6d %12.2f %12.2f %12.1f %10.2f%n", e.getKey(), runs.size(),
                    runs.stream().mapToDouble(r -> r.trips().meanWaitingTime()).average().orElse(0),
                    runs.stream().mapToDouble(r -> r.trips().meanTravelTime()).average().orElse(0),
                    runs.stream().mapToDouble(RunResult::throughputPerHour).average().orElse(0),
                    runs.stream().mapToDouble(r -> r.trips().meanStops()).average().orElse(0));
        }
    }
}
