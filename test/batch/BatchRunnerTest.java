package batch;

import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.objects.SumoStringList;
import model.TrafficLightWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import strategy.TrafficLightStrategy;
import traci.FakeTraciConnection;
import traci.TraciConnection;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatchRunnerTest {

    @TempDir
    Path dir;

    private final List<Double> controlTimes = new ArrayList<>();
    private Map<String, String> usedOptions;

    /** Records the simulation times it was called with. */
    private final TrafficLightStrategy recording = new TrafficLightStrategy() {
        @Override
        public String name() {
            return "recording";
        }

        @Override
        public void control(TraciConnection conn, Collection<TrafficLightWrapper> lights, double simTime) {
            controlTimes.add(simTime);
        }
    };

    /** A fake SUMO that runs five one-second steps and writes a trip info file on close. */
    private TraciConnection fakeSumo(Map<String, String> options) {
        usedOptions = options;
        FakeTraciConnection fake = new FakeTraciConnection() {
            @Override
            public void close() {
                super.close();
                try {
                    Files.writeString(Path.of(options.get("tripinfo-output")), TripStatisticsTest.TRIPINFO);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        };
        fake.answer(Trafficlight.getIDList(), new SumoStringList())
                .answerInOrder(Simulation.getTime(), 1.0, 2.0, 3.0, 4.0, 5.0);
        return fake;
    }

    private BatchConfig config() {
        Properties p = new Properties();
        p.setProperty("map", "maps/x.sumocfg");
        p.setProperty("duration", "5");
        p.setProperty("scale", "1.2");
        p.setProperty("seeds", "3,4");
        p.setProperty("strategies", "recording");
        p.setProperty("output", dir.resolve("r.csv").toString());
        return BatchConfig.fromProperties(p);
    }

    @Test
    void runsUntilDurationAndParsesTripInfo() throws Exception {
        BatchRunner runner = new BatchRunner((sumo, map, options) -> fakeSumo(options), name -> recording);

        RunResult result = runner.run(config(), "recording", 3);

        assertEquals(List.of(1.0, 2.0, 3.0, 4.0, 5.0), controlTimes);
        assertEquals("recording", result.strategy());
        assertEquals(2, result.trips().arrived());
        assertEquals(1440.0, result.throughputPerHour(), 1e-9); // 2 vehicles in 5 s
        assertFalse(Files.exists(Path.of(usedOptions.get("tripinfo-output"))), "temporary file is removed");
    }

    @Test
    void passesSeedScaleAndEndToSumo() throws Exception {
        BatchRunner runner = new BatchRunner((sumo, map, options) -> fakeSumo(options), name -> recording);

        runner.run(config(), "recording", 3);

        assertEquals("3", usedOptions.get("seed"));
        assertEquals("1.2", usedOptions.get("scale"));
        assertEquals("5", usedOptions.get("end"));
        assertEquals("true", usedOptions.get("tripinfo-output.write-unfinished"));
    }

    @Test
    void runAllCoversEverySeedAndWritesResults() throws Exception {
        BatchRunner runner = new BatchRunner((sumo, map, options) -> fakeSumo(options), name -> recording);
        BatchConfig config = config();

        List<RunResult> results = runner.runAll(config);
        ResultWriter.write(config.output(), results);

        assertEquals(List.of(3L, 4L), results.stream().map(RunResult::seed).toList());
        List<String> lines = Files.readAllLines(config.output());
        assertEquals(3, lines.size());
        assertTrue(lines.get(0).startsWith("map,strategy,seed,scale"));
    }
}
