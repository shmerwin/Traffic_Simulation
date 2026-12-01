package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.util.SumoCommand;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;
import java.util.Set;

import static controller.Fixtures.strings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoadClosuresTest {

    private final FakeTraciConnection fake = new FakeTraciConnection()
            .answer(Lane.getAllowed("e_0"), strings())
            .answer(Lane.getAllowed("e_1"), strings("passenger", "bus"));
    private final RoadClosures closures = new RoadClosures();

    /** Allowed classes sent with the n-th "set allowed" command. */
    private String allowedSent(int n) {
        SumoCommand cmd = fake.getSetCommands().stream()
                .filter(c -> c.input1 == Constants.CMD_SET_LANE_VARIABLE && c.input2 == Constants.LANE_ALLOWED)
                .toList().get(n);
        return String.valueOf(cmd.raw.get(cmd.raw.size() - 1)); // the list of classes
    }

    @Test
    void closingAllowsOnlyEmergencyVehiclesAndReroutesEveryone() throws Exception {
        closures.close(fake, "e", List.of("e_0", "e_1"), List.of("v1", "v2"));

        assertTrue(closures.isClosed("e"));
        assertEquals(Set.of("e"), closures.getClosedEdges());
        assertEquals(2, fake.countSets(Constants.CMD_SET_LANE_VARIABLE, Constants.LANE_ALLOWED));
        assertEquals(2, fake.countSets(Constants.CMD_SET_VEHICLE_VARIABLE, Constants.CMD_REROUTE_TRAVELTIME));
    }

    @Test
    void reopeningRestoresThePreviousPermissions() throws Exception {
        closures.close(fake, "e", List.of("e_0", "e_1"), List.of());
        closures.reopen(fake, "e", List.of("v1"));

        assertFalse(closures.isClosed("e"));
        assertEquals(4, fake.countSets(Constants.CMD_SET_LANE_VARIABLE, Constants.LANE_ALLOWED));
        assertEquals(1, fake.countSets(Constants.CMD_SET_VEHICLE_VARIABLE, Constants.CMD_REROUTE_TRAVELTIME));
        // closing sends the same "authority only" list for both lanes ...
        assertEquals(allowedSent(0), allowedSent(1));
        // ... reopening sends each lane its own previous list (all classes resp. passenger and bus)
        assertNotEquals(allowedSent(0), allowedSent(2));
        assertNotEquals(allowedSent(2), allowedSent(3));
    }

    @Test
    void closingTwiceOrReopeningAnOpenRoadDoesNothing() throws Exception {
        closures.close(fake, "e", List.of("e_0"), List.of());
        closures.close(fake, "e", List.of("e_0"), List.of());
        closures.reopen(fake, "other", List.of());

        assertEquals(1, fake.countSets(Constants.CMD_SET_LANE_VARIABLE, Constants.LANE_ALLOWED));
    }
}
