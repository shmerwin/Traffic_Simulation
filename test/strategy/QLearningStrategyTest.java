package strategy;

import model.TrafficLightWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import traci.FakeTraciConnection;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static strategy.StrategyFixtures.halting;
import static strategy.StrategyFixtures.phaseSwitches;

class QLearningStrategyTest {

    @TempDir
    Path dir;

    private final FakeTraciConnection fake = new FakeTraciConnection();

    /**
     * Learned rule in this table: in phase 0 switch when the red queue is in bucket 2 (4-7 vehicles)
     * and nothing waits on green; keep in every other known state.
     */
    private Path policyFile() throws Exception {
        Path file = dir.resolve("qtable.csv");
        Files.writeString(file, """
                # min_green=5
                # decision_interval=5
                # max_green=90
                # queue_thresholds=1,4,8,15
                # time_thresholds=10,20,30,45
                phase,green_queue,red_queue,green_time,q_keep,q_switch,visits
                0,0,2,0,-5.0,-1.0,10
                0,0,2,1,-5.0,-1.0,10
                0,0,1,0,-1.0,-3.0,10
                """);
        return file;
    }

    private QLearningStrategy strategy(TrafficLightWrapper tls) throws Exception {
        QLearningStrategy strategy = QLearningStrategy.fromFile(policyFile());
        strategy.init(fake, List.of(tls));
        return strategy;
    }

    @Test
    void loadsParametersAndTable() throws Exception {
        QLearningPolicy policy = QLearningPolicy.load(policyFile());

        assertEquals(5, policy.minGreen());
        assertEquals(90, policy.maxGreen());
        assertEquals(3, policy.stateCount());
        assertEquals("0,0,2,0", policy.stateKey(0, 0, 5, 7));
        assertEquals(QLearningPolicy.SWITCH, policy.action("0,0,2,0"));
        assertEquals(QLearningPolicy.KEEP, policy.action("0,0,1,0"));
        assertEquals(QLearningPolicy.KEEP, policy.action("2,4,4,4"), "unknown states keep green");
    }

    @Test
    void bucketsFollowTheThresholds() {
        int[] t = {1, 4, 8, 15};
        assertEquals(0, QLearningPolicy.bucket(0, t));
        assertEquals(1, QLearningPolicy.bucket(3, t));
        assertEquals(2, QLearningPolicy.bucket(4, t));
        assertEquals(4, QLearningPolicy.bucket(40, t));
    }

    @Test
    void switchesWhenThePolicySaysSo() throws Exception {
        TrafficLightWrapper tls = StrategyFixtures.light(fake, 0);
        QLearningStrategy strategy = strategy(tls);
        halting(fake, 0, 5);

        for (int t = 0; t <= 4; t++) strategy.control(fake, List.of(tls), t);
        assertEquals(0, phaseSwitches(fake), "no decision before the minimum green");

        strategy.control(fake, List.of(tls), 5);
        assertEquals(1, phaseSwitches(fake));
    }

    @Test
    void keepsGreenWhenThePolicySaysSoUntilMaximumGreen() throws Exception {
        TrafficLightWrapper tls = StrategyFixtures.light(fake, 0);
        QLearningStrategy strategy = strategy(tls);
        halting(fake, 0, 2);

        for (int t = 0; t <= 89; t++) strategy.control(fake, List.of(tls), t);
        assertEquals(0, phaseSwitches(fake));

        strategy.control(fake, List.of(tls), 90);
        assertEquals(1, phaseSwitches(fake), "maximum green always ends the phase");
    }

    @Test
    void decidesOnlyEveryDecisionInterval() throws Exception {
        TrafficLightWrapper tls = StrategyFixtures.light(fake, 0);
        QLearningStrategy strategy = strategy(tls);
        halting(fake, 0, 2);
        for (int t = 0; t <= 7; t++) strategy.control(fake, List.of(tls), t);

        halting(fake, 0, 5); // the queue grows between two decision points
        strategy.control(fake, List.of(tls), 8);
        strategy.control(fake, List.of(tls), 9);
        assertEquals(0, phaseSwitches(fake));

        strategy.control(fake, List.of(tls), 10);
        assertEquals(1, phaseSwitches(fake));
    }

    @Test
    void missingPolicyFileGivesAHelpfulError() {
        assertThrows(java.io.UncheckedIOException.class, () -> QLearningStrategy.fromFile(dir.resolve("none.csv")));
    }
}
