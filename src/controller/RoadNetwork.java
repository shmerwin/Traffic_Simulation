package controller;

import model.EdgeWrapper;
import model.MapShape;
import model.TrafficLightWrapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Static data of the loaded SUMO network: lanes for drawing, edges that are safe for spawning,
 * the traffic lights and the map boundaries. Filled once by {@link NetworkLoader}.
 */
public class RoadNetwork {

    // Lists for map visualization and logic
    private final List<EdgeWrapper> mapEdges = new ArrayList<>();
    // Cache for valid spawning edges to avoid "No route found" errors
    private final List<String> drivableEdges = new ArrayList<>();
    private final Map<String, TrafficLightWrapper> trafficLights = new HashMap<>();
    // areas of the junctions, drawn so intersections are closed surfaces
    private final List<MapShape> junctionShapes = new ArrayList<>();
    // buildings, parks, water etc. from the scenario's additional files (sorted from bottom to top layer)
    private final List<MapShape> polygons = new ArrayList<>();

    // dynamic map boundaries
    private double mapMinX, mapMinY, mapMaxX, mapMaxY;

    void setBounds(double minX, double minY, double maxX, double maxY) {
        this.mapMinX = minX; this.mapMinY = minY;
        this.mapMaxX = maxX; this.mapMaxY = maxY;
    }

    public List<EdgeWrapper> getMapEdges() { return mapEdges; }
    public List<String> getDrivableEdges() { return drivableEdges; }
    public Map<String, TrafficLightWrapper> getTrafficLights() { return trafficLights; }
    public List<MapShape> getJunctionShapes() { return junctionShapes; }
    public List<MapShape> getPolygons() { return polygons; }

    /** Removes all map data, e.g. before another map is loaded. */
    void clear() {
        mapEdges.clear();
        drivableEdges.clear();
        trafficLights.clear();
        junctionShapes.clear();
        polygons.clear();
        setBounds(0, 0, 0, 0);
    }

    public double getMapWidth() { return mapMaxX - mapMinX; }
    public double getMapHeight() { return mapMaxY - mapMinY; }
    public double getMapMaxX() { return mapMaxX; }
    public double getMapMinX() { return mapMinX; }
    public double getMapMaxY() { return mapMaxY; }
    public double getMapMinY() { return mapMinY; }
}
