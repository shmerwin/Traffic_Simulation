package controller;

import de.tudresden.sumo.config.Constants;
import model.TrafficLightWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The traffic light "J" has a green lane "g_0" and a red lane "r_0" (state "Gr").
 * The traffic light was never switched, so its last switch time is 0 and the clock is the time in phase.
 */
class AdaptiveTrafficLightLogicTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private TrafficLightWrapper tls;

    @BeforeEach
    void setUp() {
        Fixtures.trafficLight(fake, "J", List.of("g_0", "r_0"), "Gr", "yr", "rG", "ry");
        tls = new TrafficLightWrapper("J", fake);
        tls.updateData();
    }

    private long switchesAfter(long timeInPhaseMs) {
        new AdaptiveTrafficLightLogic(() -> timeInPhaseMs).apply(List.of(tls));
        return fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX);
    }

    @Test
    void keepsPhaseForAtLeastFiveSeconds() {
        Fixtures.laneLoad(fake, "g_0", 0, 0);
        Fixtures.laneLoad(fake, "r_0", 4, 4);

        assertEquals(0, switchesAfter(4_000));
    }

    @Test
    void switchesWhenCarsWaitOnRedAndNothingFlowsOnGreen() {
        Fixtures.laneLoad(fake, "g_0", 0, 0);
        Fixtures.laneLoad(fake, "r_0", 4, 4);

        assertEquals(1, switchesAfter(6_000));
    }

    @Test
    void keepsGreenWhileTrafficFlowsForUpToThirtySeconds() {
        Fixtures.laneLoad(fake, "g_0", 3, 0);
        Fixtures.laneLoad(fake, "r_0", 4, 4);

        assertEquals(0, switchesAfter(20_000));
    }

    @Test
    void switchesAfterThirtySecondsWhenBothSidesHaveTraffic() {
        Fixtures.laneLoad(fake, "g_0", 3, 0);
        Fixtures.laneLoad(fake, "r_0", 4, 4);

        assertEquals(1, switchesAfter(31_000));
    }

    @Test
    void jammedGreenLaneCountsAsEmpty() {
        // more than half of the cars on green are halting, so green is treated as not flowing
        Fixtures.laneLoad(fake, "g_0", 4, 3);
        Fixtures.laneLoad(fake, "r_0", 2, 2);

        assertEquals(1, switchesAfter(6_000));
    }

    @Test
    void doesNotSwitchWithoutDemand() {
        Fixtures.laneLoad(fake, "g_0", 0, 0);
        Fixtures.laneLoad(fake, "r_0", 0, 0);

        assertEquals(0, switchesAfter(20_000));
    }

    @Test
    void forcesSwitchAfterSixtySeconds() {
        assertEquals(1, switchesAfter(61_000));
    }
}
