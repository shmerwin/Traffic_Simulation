package strategy;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoGeometry;
import de.tudresden.sumo.objects.SumoStringList;
import de.tudresden.sumo.objects.SumoTLSController;
import de.tudresden.sumo.objects.SumoTLSPhase;
import de.tudresden.sumo.objects.SumoTLSProgram;
import model.TrafficLightWrapper;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdaptiveStrategyTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();

    private TrafficLightWrapper light() {
        SumoTLSProgram program = new SumoTLSProgram("0", 0, 0);
        program.add(new SumoTLSPhase(30, "Gr"));
        program.add(new SumoTLSPhase(30, "rG"));
        SumoTLSController controller = new SumoTLSController();
        controller.addProgram(program);
        fake.answer(Trafficlight.getControlledLanes("J"), new SumoStringList(List.of("g_0", "r_0")))
                .answer(Trafficlight.getCompleteRedYellowGreenDefinition("J"), controller)
                .answer(Trafficlight.getProgram("J"), "0")
                .answer(Trafficlight.getRedYellowGreenState("J"), "Gr")
                .answer(Trafficlight.getPhase("J"), 0)
                .answer(Lane.getShape("g_0"), new SumoGeometry()).answer(Lane.getShape("r_0"), new SumoGeometry())
                // nothing flows on green, two cars wait on red
                .answer(Lane.getLastStepVehicleNumber("g_0"), 0).answer(Lane.getLastStepHaltingNumber("g_0"), 0)
                .answer(Lane.getLastStepVehicleNumber("r_0"), 2).answer(Lane.getLastStepHaltingNumber("r_0"), 2);
        TrafficLightWrapper tls = new TrafficLightWrapper("J", fake);
        tls.updateData();
        return tls;
    }

    @Test
    void usesSimulationTimeForTheMinimumGreen() {
        TrafficLightWrapper tls = light();
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        strategy.init(fake, List.of(tls));

        strategy.control(fake, List.of(tls), 4.0);
        assertEquals(0, fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX));

        strategy.control(fake, List.of(tls), 6.0);
        assertEquals(1, fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX));
        assertEquals(6000, tls.getLastSwitchTime(), "switch time is taken from the simulation clock");

        // the next switch again needs 5 simulated seconds
        strategy.control(fake, List.of(tls), 10.0);
        assertEquals(1, fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX));
    }

    @Test
    void factoryKnowsAllStrategies() {
        for (String name : List.of("fixed", "actuated", "adaptive")) {
            assertEquals(name, TrafficLightStrategies.create(name).name());
        }
        assertTrue(TrafficLightStrategies.create(" Fixed ") instanceof FixedTimeStrategy);
        assertThrows(IllegalArgumentException.class, () -> TrafficLightStrategies.create("magic"));
    }
}
