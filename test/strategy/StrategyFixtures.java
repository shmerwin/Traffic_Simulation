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
import traci.FakeTraciConnection;

import java.util.List;

/**
 * A traffic light "J" with two incoming lanes: "ns_0" (signals 0, 1) and "ew_0" (signal 2).
 * Program: 0 = north-south green, 1 = yellow, 2 = east-west green, 3 = yellow.
 */
final class StrategyFixtures {

    static final String[] PHASES = {"GGr", "yyr", "rrG", "rry"};

    private StrategyFixtures() {
    }

    static TrafficLightWrapper light(FakeTraciConnection fake, int phase) {
        SumoTLSProgram program = new SumoTLSProgram("0", 0, 0);
        for (String state : PHASES) program.add(new SumoTLSPhase(30, state));
        SumoTLSController controller = new SumoTLSController();
        controller.addProgram(program);

        fake.answer(Trafficlight.getControlledLanes("J"), new SumoStringList(List.of("ns_0", "ns_0", "ew_0")))
                .answer(Trafficlight.getCompleteRedYellowGreenDefinition("J"), controller)
                .answer(Trafficlight.getProgram("J"), "0")
                .answer(Lane.getShape("ns_0"), new SumoGeometry())
                .answer(Lane.getShape("ew_0"), new SumoGeometry())
                .answer(Lane.getLength("ns_0"), 100.0)
                .answer(Lane.getLength("ew_0"), 100.0)
                .answer(Lane.getLastStepVehicleIDs("ns_0"), new SumoStringList())
                .answer(Lane.getLastStepVehicleIDs("ew_0"), new SumoStringList());
        setPhase(fake, phase);
        halting(fake, 0, 0);
        TrafficLightWrapper tls = new TrafficLightWrapper("J", fake);
        tls.updateData();
        return tls;
    }

    static void setPhase(FakeTraciConnection fake, int phase) {
        fake.answer(Trafficlight.getRedYellowGreenState("J"), PHASES[phase])
                .answer(Trafficlight.getPhase("J"), phase);
    }

    static void halting(FakeTraciConnection fake, int northSouth, int eastWest) {
        fake.answer(Lane.getLastStepHaltingNumber("ns_0"), northSouth)
                .answer(Lane.getLastStepHaltingNumber("ew_0"), eastWest);
    }

    static long phaseSwitches(FakeTraciConnection fake) {
        return fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX);
    }

    static long holds(FakeTraciConnection fake) {
        return fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_DURATION);
    }
}
