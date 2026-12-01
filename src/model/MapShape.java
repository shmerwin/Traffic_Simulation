package model;

import de.tudresden.sumo.objects.SumoPosition2D;

import java.util.List;

/**
 * A static outline on the map: the area of a junction or a polygon from the scenario's
 * additional files (buildings, parks, water, ...). Coordinates are stored as arrays so the
 * canvas can draw them directly, and the bounding box is kept for fast visibility checks.
 */
public record MapShape(String id, String type, double[] xs, double[] ys, boolean filled,
                       double minX, double minY, double maxX, double maxY) {

    public static MapShape of(String id, String type, List<SumoPosition2D> points, boolean filled) {
        int n = points.size();
        double[] xs = new double[n];
        double[] ys = new double[n];
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            xs[i] = points.get(i).x;
            ys[i] = points.get(i).y;
            minX = Math.min(minX, xs[i]); maxX = Math.max(maxX, xs[i]);
            minY = Math.min(minY, ys[i]); maxY = Math.max(maxY, ys[i]);
        }
        if (n == 0) minX = minY = maxX = maxY = 0;
        return new MapShape(id, type == null ? "" : type, xs, ys, filled, minX, minY, maxX, maxY);
    }

    public int size() {
        return xs.length;
    }

    public boolean intersects(double minX, double maxX, double minY, double maxY) {
        return this.minX <= maxX && this.maxX >= minX && this.minY <= maxY && this.maxY >= minY;
    }

    /** Larger side of the bounding box in meters. */
    public double extent() {
        return Math.max(maxX - minX, maxY - minY);
    }
}
