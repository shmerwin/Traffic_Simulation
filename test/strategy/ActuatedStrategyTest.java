package strategy;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.objects.SumoStringList;
import model.TrafficLightWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static strategy.StrategyFixtures.halting;
import static strategy.StrategyFixtures.holds;
import static strategy.StrategyFixtures.phaseSwitches;

/**
 * North-south has green. "car" approaches on the north-south lane, east-west traffic waits.
 */
class ActuatedStrategyTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private final ActuatedStrategy strategy = new ActuatedStrategy();
    private TrafficLightWrapper tls;

    @BeforeEach
    void setUp() throws Exception {
        tls = StrategyFixtures.light(fake, 0);
        strategy.init(fake, List.of(tls));
    }

    private void carOnGreenLaneAt(double lanePosition) {
        fake.answer(Lane.getLastStepVehicleIDs("ns_0"), new SumoStringList(List.of("car")))
                .answer(Vehicle.getLanePosition("car"), lanePosition);
    }

    private void runUntil(int lastSecond) throws Exception {
        for (int t = 1; t <= lastSecond; t++) {
            strategy.control(fake, List.of(tls), t);
        }
    }

    @Test
    void holdsGreenWhenThePhaseStarts() throws Exception {
        runUntil(1);
        assertEquals(1, holds(fake));
    }

    @Test
    void endsGreenOnGapWhenSomebodyWaitsOnRed() throws Exception {
        halting(fake, 0, 3);
        runUntil(5);   // minimum green reached in the 6th second
        assertEquals(0, phaseSwitches(fake));
        runUntil(6);
        assertEquals(1, phaseSwitches(fake));
    }

    @Test
    void extendsGreenWhileAVehicleIsOnTheDetector() throws Exception {
        halting(fake, 0, 3);
        carOnGreenLaneAt(80); // 20 m before the stop line
        runUntil(30);
        assertEquals(0, phaseSwitches(fake));
    }

    @Test
    void vehiclesFarFromTheStopLineDoNotExtendGreen() throws Exception {
        halting(fake, 0, 3);
        carOnGreenLaneAt(20); // 80 m before the stop line
        runUntil(6);
        assertEquals(1, phaseSwitches(fake));
    }

    @Test
    void endsGreenAtMaximumEvenWithTrafficOnGreen() throws Exception {
        halting(fake, 0, 3);
        carOnGreenLaneAt(80);
        runUntil(60);
        assertEquals(0, phaseSwitches(fake));
        runUntil(61);
        assertEquals(1, phaseSwitches(fake));
    }

    @Test
    void restsInGreenWithoutDemandOnRed() throws Exception {
        runUntil(120);
        assertEquals(0, phaseSwitches(fake));
    }

    @Test
    void doesNothingDuringYellow() throws Exception {
        StrategyFixtures.setPhase(fake, 1);
        tls.updateData();
        halting(fake, 0, 3);
        runUntil(10);
        assertEquals(0, phaseSwitches(fake));
        assertEquals(0, holds(fake));
    }
}
