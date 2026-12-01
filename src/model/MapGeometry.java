package model;

import de.tudresden.sumo.objects.SumoPosition2D;

import java.util.List;

/**
 * Small geometry helpers for picking things on the map.
 */
public final class MapGeometry {

    private MapGeometry() {
    }

    /** Shortest distance from a point to a polyline (infinite for an empty line). */
    public static double distanceToPolyline(double x, double y, List<SumoPosition2D> line) {
        if (line.isEmpty()) return Double.POSITIVE_INFINITY;
        if (line.size() == 1) return Math.hypot(x - line.get(0).x, y - line.get(0).y);
        double best = Double.POSITIVE_INFINITY;
        for (int i = 1; i < line.size(); i++) {
            best = Math.min(best, distanceToSegment(x, y, line.get(i - 1), line.get(i)));
        }
        return best;
    }

    static double distanceToSegment(double x, double y, SumoPosition2D a, SumoPosition2D b) {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double lengthSquared = dx * dx + dy * dy;
        double t = lengthSquared == 0 ? 0 : ((x - a.x) * dx + (y - a.y) * dy) / lengthSquared;
        t = Math.max(0, Math.min(1, t));
        return Math.hypot(x - (a.x + t * dx), y - (a.y + t * dy));
    }
}
