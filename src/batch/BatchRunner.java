package batch;

import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.objects.SumoStringList;
import model.TrafficLightWrapper;
import strategy.TrafficLightStrategy;
import traci.SumoTraciAdapter;
import traci.TraciConnection;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * Runs SUMO headless for a fixed simulated time with one traffic light strategy and
 * computes key figures from SUMO's trip information output.
 */
public class BatchRunner {

    private static final Logger log = Logger.getLogger(BatchRunner.class.getName());

    /** Starts SUMO with extra command line options. Replaced by a fake in tests. */
    @FunctionalInterface
    public interface Launcher {
        TraciConnection start(String sumoBinary, String configFile, Map<String, String> options) throws Exception;
    }

    private final Launcher launcher;
    private final Function<String, TrafficLightStrategy> strategies;

    public BatchRunner(Function<String, TrafficLightStrategy> strategies) {
        this(SumoTraciAdapter::start, strategies);
    }

    public BatchRunner(Launcher launcher, Function<String, TrafficLightStrategy> strategies) {
        this.launcher = launcher;
        this.strategies = strategies;
    }

    /**
     * Runs every combination of strategy and seed from the configuration.
     */
    public List<RunResult> runAll(BatchConfig config) throws Exception {
        List<RunResult> results = new ArrayList<>();
        int n = 0;
        for (long seed : config.seeds()) {
            for (String strategy : config.strategies()) {
                n++;
                RunResult r = run(config, strategy, seed);
                results.add(r);
                System.out.printf(Locale.US, "[%d/%d] %-9s seed=%-4d waiting=%7.2fs travel=%7.2fs arrived=%5d stops=%.2f (%.1fs)%n",
                        n, config.runCount(), strategy, seed, r.trips().meanWaitingTime(), r.trips().meanTravelTime(),
                        r.trips().arrived(), r.trips().meanStops(), r.wallTimeSeconds());
            }
        }
        return results;
    }

    /**
     * Runs one scenario until {@code durationSeconds} of simulated time have passed.
     */
    public RunResult run(BatchConfig config, String strategyName, long seed) throws Exception {
        TrafficLightStrategy strategy = strategies.apply(strategyName);
        Path tripinfo = Files.createTempFile("tripinfo-", ".xml");
        long start = System.nanoTime();

        TraciConnection conn = launcher.start(config.sumoBinary(), config.map(), sumoOptions(config, seed, tripinfo));
        try {
            List<TrafficLightWrapper> lights = loadTrafficLights(conn);
            strategy.init(conn, lights);

            double simTime = 0;
            while (simTime < config.durationSeconds()) {
                conn.do_timestep();
                simTime = (double) conn.do_job_get(Simulation.getTime());
                for (TrafficLightWrapper tls : lights) {
                    tls.updateData();
                }
                strategy.control(conn, lights, simTime);
            }
        } finally {
            if (!conn.isClosed()) conn.close();
        }

        waitUntilWritten(tripinfo);
        TripStatistics trips = TripStatistics.parse(tripinfo);
        Files.deleteIfExists(tripinfo);

        double wallTime = (System.nanoTime() - start) / 1e9;
        return new RunResult(config.map(), strategy.name(), seed, config.scale(), config.durationSeconds(), trips, wallTime);
    }

    static Map<String, String> sumoOptions(BatchConfig config, long seed, Path tripinfo) {
        Map<String, String> options = new LinkedHashMap<>();
        options.put("seed", Long.toString(seed));
        options.put("scale", Double.toString(config.scale()));
        options.put("end", Integer.toString(config.durationSeconds()));
        options.put("tripinfo-output", tripinfo.toAbsolutePath().toString());
        options.put("tripinfo-output.write-unfinished", "true");
        options.put("no-step-log", "true");
        options.put("no-warnings", "true");
        options.put("duration-log.disable", "true");
        return options;
    }

    private static List<TrafficLightWrapper> loadTrafficLights(TraciConnection conn) throws Exception {
        List<TrafficLightWrapper> lights = new ArrayList<>();
        for (String id : (SumoStringList) conn.do_job_get(Trafficlight.getIDList())) {
            lights.add(new TrafficLightWrapper(id, conn));
        }
        return lights;
    }

    /**
     * SUMO writes the trip information when it shuts down after the connection was closed.
     */
    private static void waitUntilWritten(Path tripinfo) throws IOException, InterruptedException {
        long deadline = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < deadline) {
            if (Files.size(tripinfo) > 0
                    && Files.readString(tripinfo, StandardCharsets.UTF_8).trim().endsWith("</tripinfos>")) {
                return;
            }
            Thread.sleep(100);
        }
        log.warning("Trip info output did not complete in time: " + tripinfo);
        throw new IOException("SUMO did not finish writing " + tripinfo);
    }
}
