package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.objects.SumoBoundingBox;
import de.tudresden.sumo.objects.SumoStage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static controller.Fixtures.strings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkLoaderTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private final RoadNetwork network = new RoadNetwork();

    @BeforeEach
    void setUp() {
        fake.answer(Simulation.getNetBoundary(), new SumoBoundingBox(-10, 20, 110, 220))
                .answer(Lane.getIDList(), strings("a_0", "a_1", "b_0", ":J1_0_0", "bus_0", "island_0"))
                // a: no restrictions, b: passenger explicitly allowed, bus: bus only, island: allowed but unreachable
                .answer(Lane.getAllowed("a_0"), strings()).answer(Lane.getDisallowed("a_0"), strings())
                .answer(Lane.getAllowed("a_1"), strings()).answer(Lane.getDisallowed("a_1"), strings("passenger"))
                .answer(Lane.getAllowed("b_0"), strings("passenger", "bus")).answer(Lane.getDisallowed("b_0"), strings())
                .answer(Lane.getAllowed("bus_0"), strings("bus")).answer(Lane.getDisallowed("bus_0"), strings())
                .answer(Lane.getAllowed("island_0"), strings()).answer(Lane.getDisallowed("island_0"), strings())
                .answer(Simulation.findRoute("a", "a", "DEFAULT_VEHTYPE", 0.0, 0), new SumoStage())
                .answer(Simulation.findRoute("b", "b", "DEFAULT_VEHTYPE", 0.0, 0), new SumoStage())
                .fail(Simulation.findRoute("island", "island", "DEFAULT_VEHTYPE", 0.0, 0))
                .answer(Trafficlight.getIDList(), strings("J1"));
        Fixtures.trafficLight(fake, "J1", List.of("a_0", "b_0"), "Gr", "yr", "rG", "ry");
    }

    @Test
    void readsBoundariesFromBoundingBox() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        assertEquals(-10, network.getMapMinX());
        assertEquals(220, network.getMapMaxY());
        assertEquals(120, network.getMapWidth());
        assertEquals(200, network.getMapHeight());
    }

    @Test
    void keepsAllLanesForDrawing() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        assertEquals(6, network.getMapEdges().size());
    }

    @Test
    void onlyReachablePassengerEdgesAreSpawnable() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        // internal lanes, bus-only lanes and edges without a route are dropped; "a" counts once
        assertEquals(List.of("a", "b"), network.getDrivableEdges());
    }

    @Test
    void loadsTrafficLightsWithTheirPhases() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        assertTrue(network.getTrafficLights().containsKey("J1"));
        assertEquals(4, network.getTrafficLights().get("J1").getNumPhases());
    }
}
