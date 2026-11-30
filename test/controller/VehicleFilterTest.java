package controller;

import javafx.scene.paint.Color;
import model.VehicleWrapper;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins down the behaviour of the vehicle filter used by the map, the statistics panel and the exports.
 */
class VehicleFilterTest {

    private static VehicleWrapper car(Color color) {
        FakeTraciConnection fake = new FakeTraciConnection();
        Fixtures.vehicle(fake, "v", 0, 0, 0, "e1");
        VehicleWrapper car = new VehicleWrapper("v", fake);
        car.setColor(color);
        return car;
    }

    @Test
    void allFilterMatchesEverything() {
        SimulationController controller = new SimulationController("sumo", "test.sumocfg");
        assertTrue(controller.matchesFilter(car(Color.RED)));
        assertTrue(controller.matchesFilter(car(Color.BLACK)));
    }

    @Test
    void colorFiltersOnlyMatchTheirColor() {
        SimulationController controller = new SimulationController("sumo", "test.sumocfg");

        controller.setActiveFilter("Red Vehicles");
        assertTrue(controller.matchesFilter(car(Color.RED)));
        assertFalse(controller.matchesFilter(car(Color.BLUE)));

        controller.setActiveFilter("Blue Vehicles");
        assertTrue(controller.matchesFilter(car(Color.BLUE)));
        assertFalse(controller.matchesFilter(car(Color.GREEN)));

        controller.setActiveFilter("Yellow Vehicles");
        assertTrue(controller.matchesFilter(car(Color.YELLOW)));
        assertFalse(controller.matchesFilter(car(Color.BLACK)));
    }

    @Test
    void nullFilterFallsBackToAll() {
        SimulationController controller = new SimulationController("sumo", "test.sumocfg");
        controller.setActiveFilter(null);
        assertTrue(controller.matchesFilter(car(Color.WHITE)));
    }
}
