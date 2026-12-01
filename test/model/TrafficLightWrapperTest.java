package model;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoGeometry;
import de.tudresden.sumo.objects.SumoStringList;
import de.tudresden.sumo.objects.SumoTLSController;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrafficLightWrapperTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();

    @Test
    void programThatCannotBeReadIsOnlyQueriedOnceMore() {
        lightWithoutPhases();
        TrafficLightWrapper tls = new TrafficLightWrapper("J", fake);

        for (int i = 0; i < 5; i++) tls.nextPhase();

        // once in the constructor, once more on the first switch attempt
        assertEquals(2, fake.queryCount(Trafficlight.getCompleteRedYellowGreenDefinition("J")));
        assertEquals(0, fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX));
    }

    /** A program without phases that TraaS can decode. */
    private void lightWithoutPhases() {
        fake.answer(Trafficlight.getControlledLanes("J"), new SumoStringList(List.of("a_0")))
                .answer(Trafficlight.getCompleteRedYellowGreenDefinition("J"), new SumoTLSController())
                .answer(Trafficlight.getProgram("J"), "0")
                .answer(Lane.getShape("a_0"), new SumoGeometry());
    }
}
