package controller;

import model.VehicleWrapper;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SimulationStatisticsTest {

    private final FakeTraciConnection fake = new FakeTraciConnection();
    private final VehicleFilter filter = new VehicleFilter(new RoadNetwork());
    private final SimulationStatistics statistics = new SimulationStatistics(filter);

    private VehicleWrapper car(String id, double speedMs, String road) {
        Fixtures.vehicle(fake, id, 0, 0, speedMs, road);
        VehicleWrapper car = new VehicleWrapper(id, fake);
        car.updateData();
        return car;
    }

    @Test
    void averageSpeedIsInKilometersPerHour() {
        statistics.update(List.of(car("a", 10, "e1"), car("b", 20, "e1")));

        assertEquals(54.0, statistics.getCurrentAvgSpeed(), 1e-9);
        assertEquals(List.of(54.0), statistics.getSpeedHistory());
    }

    @Test
    void noVehiclesMeansZeroSpeed() {
        statistics.update(List.of());

        assertEquals(0.0, statistics.getCurrentAvgSpeed());
    }

    @Test
    void averageRespectsTheActiveFilter() {
        filter.setActiveFilter("Fast Vehicles (>40 km/h)");
        statistics.update(List.of(car("slow", 2, "e1"), car("fast", 15, "e1")));

        assertEquals(54.0, statistics.getCurrentAvgSpeed(), 1e-9);
    }

    @Test
    void historyKeepsTheLast200Points() {
        for (int i = 0; i < 250; i++) {
            statistics.update(List.of());
        }
        assertEquals(200, statistics.getSpeedHistory().size());
    }

    @Test
    void edgeDensityCountsVehiclesPerDrivableEdge() {
        List<VehicleWrapper> cars = List.of(
                car("a", 1, "e1"),
                car("b", 1, "e2"), car("c", 1, "e2"),
                car("d", 1, "e3"), car("e", 1, "e3"), car("f", 1, "e3"),
                car("g", 1, ":J1_0"));

        int[] bins = statistics.edgeDensityBins(cars, List.of("e0", "e1", "e2", "e3"));

        // 0 | 1 | 2 | 3-5 | 6-10 | >10 vehicles; internal lanes are ignored
        assertArrayEquals(new int[]{1, 1, 1, 1, 0, 0}, bins);
    }

    @Test
    void freshVehiclesLandInTheFirstTravelTimeBin() {
        int[] bins = statistics.travelTimeBins(List.of(car("a", 1, "e1"), car("b", 1, "e1")));

        assertArrayEquals(new int[]{2, 0, 0, 0, 0}, bins);
    }
}
