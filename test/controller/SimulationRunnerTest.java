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

    @Test
    void singleStepIsOnlyAcceptedWhilePaused() throws Exception {
        runner.connect("sumo", "test.sumocfg");
        runner.resume();
        runner.stepOnce();
        runner.pause();
        java.util.concurrent.atomic.AtomicInteger steps = new java.util.concurrent.atomic.AtomicInteger();
        runner.startLoop((conn, step) -> steps.incrementAndGet(), () -> {});
        Thread.sleep(400);
        assertEquals(0, steps.get(), "a step requested while running is not kept for later");

        runner.stepOnce();
        long deadline = System.currentTimeMillis() + 2000;
        while (steps.get() == 0 && System.currentTimeMillis() < deadline) Thread.sleep(10);
        Thread.sleep(300);
        runner.stop();
        assertEquals(1, steps.get());
    }
}
