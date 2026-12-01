package model;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoColor;
import de.tudresden.sumo.objects.SumoGeometry;
import de.tudresden.sumo.objects.SumoStringList;
import de.tudresden.sumo.objects.SumoTLSController;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The wrappers subscribe to the values they read every step, so SUMO can send them with the time step.
 */
class SubscriptionUseTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();

    @Test
    void vehicleSubscribesToPositionAngleSpeedAndRoad() {
        fake.answer(Vehicle.getColor("car"), new SumoColor(255, 255, 0, 255))
                .answer(Vehicle.getLength("car"), 5.0).answer(Vehicle.getWidth("car"), 1.8)
                .answer(Vehicle.getTypeID("car"), "t");

        new VehicleWrapper("car", fake);

        assertEquals(List.of("vehicle car " + Constants.VAR_POSITION + " " + Constants.VAR_ANGLE + " "
                + Constants.VAR_SPEED + " " + Constants.VAR_ROAD_ID), fake.getSubscriptions());
    }

    @Test
    void trafficLightSubscribesToStateAndEachControlledLaneOnce() {
        lightWithoutPhases();

        new TrafficLightWrapper("J", fake);

        String lane = " " + Constants.LAST_STEP_VEHICLE_NUMBER + " " + Constants.LAST_STEP_VEHICLE_HALTING_NUMBER;
        assertEquals(List.of(
                "trafficlight J " + Constants.TL_RED_YELLOW_GREEN_STATE + " " + Constants.TL_CURRENT_PHASE,
                "lane a_0" + lane,
                "lane b_0" + lane), fake.getSubscriptions());
    }

    /** Two lanes, "a_0" with two signals; the program has no phases TraaS can decode. */
    private void lightWithoutPhases() {
        fake.answer(Trafficlight.getControlledLanes("J"), new SumoStringList(List.of("a_0", "a_0", "b_0")))
                .answer(Trafficlight.getCompleteRedYellowGreenDefinition("J"), new SumoTLSController())
                .answer(Trafficlight.getProgram("J"), "0")
                .answer(Lane.getShape("a_0"), new SumoGeometry())
                .answer(Lane.getShape("b_0"), new SumoGeometry());
    }
}
