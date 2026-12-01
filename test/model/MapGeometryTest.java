package model;

import de.tudresden.sumo.objects.SumoPosition2D;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapGeometryTest {

    private final List<SumoPosition2D> lShape = List.of(
            new SumoPosition2D(0, 0), new SumoPosition2D(10, 0), new SumoPosition2D(10, 10));

    @Test
    void distanceToTheClosestSegment() {
        assertEquals(2.0, MapGeometry.distanceToPolyline(5, 2, lShape), 1e-9);
        assertEquals(3.0, MapGeometry.distanceToPolyline(13, 5, lShape), 1e-9);
    }

    @Test
    void beyondTheEndsTheDistanceIsToTheEndPoint() {
        assertEquals(5.0, MapGeometry.distanceToPolyline(-3, 4, lShape), 1e-9);
    }

    @Test
    void emptyAndSinglePointLines() {
        assertEquals(Double.POSITIVE_INFINITY, MapGeometry.distanceToPolyline(0, 0, List.of()));
        assertEquals(5.0, MapGeometry.distanceToPolyline(3, 4, List.of(new SumoPosition2D(0, 0))), 1e-9);
    }
}
