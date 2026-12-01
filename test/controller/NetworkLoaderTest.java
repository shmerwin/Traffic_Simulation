package controller;

import de.tudresden.sumo.cmd.Junction;
import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Polygon;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.objects.SumoBoundingBox;
import de.tudresden.sumo.objects.SumoGeometry;
import de.tudresden.sumo.objects.SumoPosition2D;
import de.tudresden.sumo.objects.SumoStage;
import org.junit.jupiter.api.BeforeEach;
import model.MapShape;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static controller.Fixtures.strings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        fake.answer(NetworkLoader.streetNameQuery("a"), "Zeil")
                .answer(NetworkLoader.streetNameQuery("b"), "Hasengasse");

        double[][] square = {{0, 0}, {10, 0}, {10, 10}, {0, 10}, {0, 0}};
        fake.answer(Junction.getIDList(), strings("J1", "dead_end"))
                .answer(Junction.getShape("J1"), geometry(square))
                .answer(Junction.getShape("dead_end"), geometry(new double[][]{{0, 0}}))
                .answer(Polygon.getIDList(), strings("house", "park", "fence"))
                .answer(Polygon.getShape("house"), geometry(square)).answer(Polygon.getType("house"), "building.yes")
                .answer(Polygon.getShape("park"), geometry(square)).answer(Polygon.getType("park"), "leisure.park")
                .answer(Polygon.getShape("fence"), geometry(new double[][]{{0, 0}, {5, 5}, {9, 2}}))
                .answer(Polygon.getType("fence"), "barrier.fence");
    }

    private static SumoGeometry geometry(double[][] points) {
        SumoGeometry geometry = new SumoGeometry();
        for (double[] p : points) geometry.add(new SumoPosition2D(p[0], p[1]));
        return geometry;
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

    @Test
    void loadsJunctionAreasWithAtLeastThreePoints() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        assertEquals(1, network.getJunctionShapes().size());
        MapShape junction = network.getJunctionShapes().get(0);
        assertEquals("J1", junction.id());
        assertEquals(10, junction.maxX());
        assertTrue(junction.intersects(5, 20, 5, 20));
        assertFalse(junction.intersects(11, 20, 0, 20));
    }

    @Test
    void loadsPolygonsWithBuildingsOnTop() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        List<MapShape> polygons = network.getPolygons();
        assertEquals(List.of("park", "fence", "house"), polygons.stream().map(MapShape::id).toList());
        assertTrue(polygons.get(0).filled(), "closed outline is an area");
        assertFalse(polygons.get(1).filled(), "open outline is a line");
    }

    @Test
    void namesTrafficLightsAfterTheirStreets() throws Exception {
        new NetworkLoader(fake).loadInto(network);

        assertEquals("Zeil / Hasengasse", network.getTrafficLights().get("J1").getDisplayName());
    }
}
