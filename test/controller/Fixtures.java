package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.objects.SumoColor;
import de.tudresden.sumo.objects.SumoPosition2D;
import de.tudresden.sumo.objects.SumoStringList;
import de.tudresden.sumo.objects.SumoTLSController;
import de.tudresden.sumo.objects.SumoTLSPhase;
import de.tudresden.sumo.objects.SumoTLSProgram;
import traci.FakeTraciConnection;

import java.util.List;

/**
 * Helpers that teach a {@link FakeTraciConnection} the queries the model wrappers send.
 */
final class Fixtures {

    private Fixtures() {
    }

    static SumoStringList strings(String... values) {
        return new SumoStringList(List.of(values));
    }

    /** Static and dynamic vehicle data as read by {@code VehicleWrapper}. */
    static void vehicle(FakeTraciConnection fake, String id, double x, double y, double speed, String road) {
        fake.answer(Vehicle.getColor(id), new SumoColor(100, 100, 100, 255))
                .answer(Vehicle.getLength(id), 5.0)
                .answer(Vehicle.getWidth(id), 1.8)
                .answer(Vehicle.getTypeID(id), "DEFAULT_VEHTYPE")
                .answer(Vehicle.getPosition(id), new SumoPosition2D(x, y))
                .answer(Vehicle.getAngle(id), 90.0)
                .answer(Vehicle.getSpeed(id), speed)
                .answer(Vehicle.getRoadID(id), road);
    }

    /**
     * A traffic light controlling the given lanes with a program of the given phase states.
     */
    static void trafficLight(FakeTraciConnection fake, String id, List<String> lanes, String... phaseStates) {
        SumoTLSProgram program = new SumoTLSProgram("0", 0, 0);
        for (String state : phaseStates) {
            program.add(new SumoTLSPhase(30, state));
        }
        SumoTLSController controller = new SumoTLSController();
        controller.addProgram(program);

        fake.answer(Trafficlight.getControlledLanes(id), new SumoStringList(lanes))
                .answer(Trafficlight.getCompleteRedYellowGreenDefinition(id), controller)
                .answer(Trafficlight.getProgram(id), "0")
                .answer(Trafficlight.getRedYellowGreenState(id), phaseStates[0])
                .answer(Trafficlight.getPhase(id), 0);
        for (String lane : lanes) {
            fake.answer(Lane.getShape(lane), new de.tudresden.sumo.objects.SumoGeometry());
        }
    }

    /** Vehicle counts on a lane as used by the phase analysis. */
    static void laneLoad(FakeTraciConnection fake, String lane, int vehicles, int halting) {
        fake.answer(Lane.getLastStepVehicleNumber(lane), vehicles)
                .answer(Lane.getLastStepHaltingNumber(lane), halting);
    }
}
