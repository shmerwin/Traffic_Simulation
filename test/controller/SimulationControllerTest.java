package controller;

import de.tudresden.sumo.cmd.Junction;
import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Polygon;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.objects.SumoBoundingBox;
import de.tudresden.sumo.objects.SumoStage;
import de.tudresden.sumo.config.Constants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import static controller.Fixtures.strings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wires the controller against a fake SUMO and checks the parts the GUI relies on.
 */
class SimulationControllerTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private SimulationController controller;

    @BeforeEach
    void setUp() {
        fake.answer(Simulation.getNetBoundary(), new SumoBoundingBox(0, 0, 100, 100))
                .answer(Lane.getIDList(), strings("a_0", "b_0"))
                .answer(Lane.getAllowed("a_0"), strings()).answer(Lane.getDisallowed("a_0"), strings())
                .answer(Lane.getAllowed("b_0"), strings()).answer(Lane.getDisallowed("b_0"), strings())
                .answer(Simulation.findRoute("a", "a", "DEFAULT_VEHTYPE", 0.0, 0), new SumoStage())
                .answer(Simulation.findRoute("b", "b", "DEFAULT_VEHTYPE", 0.0, 0), new SumoStage())
                .answer(Trafficlight.getIDList(), strings())
                .answer(Junction.getIDList(), strings())
                .answer(Polygon.getIDList(), strings())
                .answer(Simulation.getArrivedNumber(), 0);
        controller = new SimulationController("sumo", "test.sumocfg", (sumo, config) -> fake);
    }

    @AfterEach
    void tearDown() {
        controller.stop();
    }

    @Test
    void startConnectionLoadsTheNetworkAndStaysPaused() throws Exception {
        controller.startConnection();

        assertEquals(java.util.List.of("Random Route", "a", "b"), controller.getRouteList());
        assertEquals(100, controller.getMapWidth());
        assertTrue(controller.isPaused());
    }

    @Test
    void stepSynchronizesVehiclesWithSumo() throws Exception {
        Fixtures.vehicle(fake, "v1", 10, 80, 10, "a");
        Fixtures.vehicle(fake, "v2", 10, 20, 0, "b");
        fake.answerInOrder(Vehicle.getIDList(), strings("v1", "v2"), strings("v2"));
        controller.startConnection();

        controller.afterStep(fake, 1);
        assertEquals(2, controller.getActiveVehicles().size());
        assertEquals(18.0, controller.getCurrentAvgSpeed(), 1e-9);

        controller.afterStep(fake, 2);
        assertEquals(java.util.Set.of("v2"), controller.getActiveVehicles().keySet());
        assertEquals(2, controller.getSpeedHistory().size());
    }

    @Test
    void positionFilterUsesMapCenter() throws Exception {
        Fixtures.vehicle(fake, "north", 10, 80, 10, "a");
        Fixtures.vehicle(fake, "south", 10, 20, 10, "b");
        fake.answer(Vehicle.getIDList(), strings("north", "south"));
        controller.startConnection();
        controller.afterStep(fake, 1);

        controller.setActiveFilter("North Side");

        assertTrue(controller.matchesFilter(controller.getActiveVehicles().get("north")));
        assertEquals(false, controller.matchesFilter(controller.getActiveVehicles().get("south")));
    }

    @Test
    void stopClosesTheConnection() throws Exception {
        controller.startConnection();
        controller.stop();

        assertTrue(fake.isClosed());
    }

    @Test
    void failingStartIsReportedAsSimulationException() {
        SimulationController broken = new SimulationController("sumo", "missing.sumocfg", (sumo, config) -> {
            throw new java.io.IOException("sumo not found");
        });

        assertThrows(SimulationException.class, broken::startConnection);
    }

    @Test
    void signalModeChangesBeforeTheNextControlStepAndResetsPhases() throws Exception {
        fake.answer(Trafficlight.getIDList(), strings("J1"))
                .answer(Vehicle.getIDList(), strings())
                .answer(Simulation.getTime(), 10.0);
        Fixtures.trafficLight(fake, "J1", java.util.List.of("a_0", "b_0"), "Gr", "yr", "rG", "ry");
        controller.startConnection();

        controller.setSignalMode("fixed");
        assertEquals("adaptive", controller.getSignalMode(), "applied by the simulation thread, not immediately");

        controller.afterStep(fake, 1);
        assertEquals("fixed", controller.getSignalMode());
        // the light is put back to the normal timing of its current phase once
        assertEquals(1, fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX));

        controller.afterStep(fake, 2);
        assertEquals(1, fake.countSets(Constants.CMD_SET_TL_VARIABLE, Constants.TL_PHASE_INDEX), "fixed time does not switch");
    }

    @Test
    void unknownSignalModeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> controller.setSignalMode("magic"));
    }

    @Test
    void remainingRouteStartsAtTheCurrentEdge() throws Exception {
        fake.answer(Vehicle.getRoute("v1"), strings("a", "b", "c"))
                .answer(Vehicle.getRouteIndex("v1"), 1);
        controller.startConnection();

        assertEquals(java.util.List.of("b", "c"), controller.getRemainingRoute("v1"));
        assertEquals(java.util.List.of(), controller.getRemainingRoute("unknown"));
    }

    @Test
    void streetNamesAreAskedOnce() throws Exception {
        fake.answer(NetworkLoader.streetNameQuery("a"), "Zeil");
        controller.startConnection();
        int before = fake.queryCount(NetworkLoader.streetNameQuery("a"));

        assertEquals("Zeil", controller.getStreetName("a"));
        assertEquals("Zeil", controller.getStreetName("a"));
        assertEquals(before + 1, fake.queryCount(NetworkLoader.streetNameQuery("a")));
        assertEquals("", controller.getStreetName(":J1_0"), "lanes inside junctions have no street");
    }

    @Test
    void loadingAnotherScenarioClosesTheOldOneAndStartsTheNewOneOnPlay() throws Exception {
        java.util.List<String> opened = new java.util.ArrayList<>();
        SimulationController switching = new SimulationController("sumo", "first.sumocfg", (sumo, config) -> {
            opened.add(config);
            return fake;
        });
        switching.startConnection();
        assertEquals(3, switching.getRouteList().size());

        switching.loadScenario("second.sumocfg");

        assertTrue(fake.isClosed());
        assertEquals("second.sumocfg", switching.getConfigFile());
        assertEquals(java.util.List.of("Random Route"), switching.getRouteList(), "old map data is gone");
        assertEquals(0, switching.getMapWidth());
        assertTrue(switching.isPaused());

        switching.startConnection();
        assertEquals(java.util.List.of("first.sumocfg", "second.sumocfg"), opened);
        switching.stop();
    }

    @Test
    void knownScenariosExist() {
        for (String file : SimulationController.SCENARIOS.values()) {
            assertTrue(new java.io.File(file).isFile(), file);
        }
    }
}
