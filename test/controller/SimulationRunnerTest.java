package controller;

import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulationRunnerTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private final SimulationRunner runner = new SimulationRunner((sumo, config) -> fake, new Object());

    @Test
    void stepAdvancesSumoAndCallsHandlerWithStepNumber() throws Exception {
        List<Long> seen = new ArrayList<>();
        runner.connect("sumo", "test.sumocfg");

        runner.step((conn, step) -> seen.add(step));
        runner.step((conn, step) -> seen.add(step));

        assertEquals(2, fake.getSteps());
        assertEquals(List.of(1L, 2L), seen);
        assertEquals(2, runner.getCurrentStep());
    }

    @Test
    void startsPausedAndCanBeResumed() throws Exception {
        runner.connect("sumo", "test.sumocfg");
        assertTrue(runner.isPaused());

        runner.resume();
        assertEquals(false, runner.isPaused());
    }

    @Test
    void speedMultiplierShortensTheDelay() {
        runner.setSpeedMultiplier(5);
        assertEquals(100, runner.getSimDelay());

        runner.setSpeedMultiplier(0); // ignored
        assertEquals(100, runner.getSimDelay());
    }

    @Test
    void stopClosesConnection() throws Exception {
        runner.connect("sumo", "test.sumocfg");
        runner.stop();

        assertTrue(fake.isClosed());
        assertEquals(false, runner.isRunning());
    }
}
