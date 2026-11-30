package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Vehicletype;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoStage;
import javafx.scene.paint.Color;
import model.VehicleWrapper;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import static controller.Fixtures.strings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleSpawnerTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private final Map<String, VehicleWrapper> vehicles = new ConcurrentHashMap<>();

    private VehicleSpawner spawner(List<String> edges) {
        return new VehicleSpawner(fake, new Object(), edges, vehicles, new Random(1));
    }

    private static SumoStage route(String... edges) {
        SumoStage stage = new SumoStage();
        stage.edges = strings(edges);
        return stage;
    }

    @Test
    void clampsStartSpeedToOneAndAHalfTimesTheLimit() {
        fake.answer(Lane.getMaxSpeed("a_0"), 10.0).answer(Vehicletype.getMaxSpeed("car"), 20.0);

        assertEquals(30.0, spawner(List.of("a", "b")).clampSpeed("a", "car", 100.0));
        assertEquals(12.0, spawner(List.of("a", "b")).clampSpeed("a", "car", 12.0));
    }

    @Test
    void fallsBackToFourteenMetersPerSecondWhenLimitsAreUnknown() {
        fake.fail(Lane.getMaxSpeed("a_0"));

        assertEquals(14.0, spawner(List.of("a", "b")).clampSpeed("a", "car", 30.0));
        assertEquals(8.0, spawner(List.of("a", "b")).clampSpeed("a", "car", 8.0));
    }

    @Test
    void generatesRouteToAnotherEdge() throws Exception {
        fake.answer(Simulation.findRoute("a", "b", "DEFAULT_VEHTYPE", -1.0, 0), route("a", "b"));

        String routeId = spawner(List.of("a", "b")).generateRouteFrom("v1", "a");

        assertNotNull(routeId);
        assertTrue(routeId.startsWith("route_v1_"));
        assertEquals(1, fake.countSets(Constants.CMD_SET_ROUTE_VARIABLE, Constants.ADD));
    }

    @Test
    void givesUpWhenNoRouteIsFound() throws Exception {
        fake.fail(Simulation.findRoute("a", "b", "DEFAULT_VEHTYPE", -1.0, 0));

        assertNull(spawner(List.of("a", "b")).generateRouteFrom("v1", "a"));
        assertNull(spawner(List.of("a")).generateRouteFrom("v1", "a"));
    }

    @Test
    void spawnAddsVehicleOnSelectedEdge() {
        fake.answer(Lane.getMaxSpeed("a_0"), 10.0).answer(Vehicletype.getMaxSpeed("DEFAULT_VEHTYPE"), 50.0)
                .answer(Simulation.findRoute("a", "b", "DEFAULT_VEHTYPE", -1.0, 0), route("a", "b"));
        Fixtures.vehicle(fake, "car1", 0, 0, 0, "a");

        spawner(List.of("a", "b")).spawn("car1", "DEFAULT_VEHTYPE", "a", Color.RED, 5.0);

        assertEquals(1, fake.countSets(Constants.CMD_SET_VEHICLE_VARIABLE, Constants.ADD));
        assertEquals(Color.RED, vehicles.get("car1").getColor());
    }

    @Test
    void spawnIgnoresUnknownEdges() {
        spawner(List.of("a", "b")).spawn("car1", "DEFAULT_VEHTYPE", "nowhere", Color.RED, 5.0);

        assertTrue(fake.getSetCommands().isEmpty());
        assertTrue(vehicles.isEmpty());
    }
}
