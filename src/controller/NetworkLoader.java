package controller;

import de.tudresden.sumo.cmd.Junction;
import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Polygon;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoBoundingBox;
import de.tudresden.sumo.objects.SumoGeometry;
import de.tudresden.sumo.objects.SumoPosition2D;
import de.tudresden.sumo.objects.SumoStringList;
import de.tudresden.sumo.util.SumoCommand;
import model.EdgeWrapper;
import model.MapShape;
import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reads the static network (boundaries, lanes, drivable edges, traffic lights) from SUMO
 * into a {@link RoadNetwork}. Must be called while holding the TraCI lock.
 */
public class NetworkLoader {

    private static final Logger log = Logger.getLogger(NetworkLoader.class.getName());

    private final TraciConnection conn;

    public NetworkLoader(TraciConnection conn) {
        this.conn = conn;
    }

    /**
     * Loads boundaries and map data into the given network.
     */
    public void loadInto(RoadNetwork network) throws Exception {
        // Retrieve map boundaries for coordinate transformation (SUMO to JavaFX)
        Object bounds = conn.do_job_get(Simulation.getNetBoundary());
        if (bounds instanceof SumoBoundingBox bbox) {
            network.setBounds(bbox.x_min, bbox.y_min, bbox.x_max, bbox.y_max);
        } else if (bounds instanceof SumoGeometry geom) {
            calculateBoundsFromGeometry(geom, network);
        }

        // Load the road network and traffic lights
        loadMapData(network);

        // Shapes that are only used for drawing the map
        loadJunctionShapes(network);
        loadPolygons(network);
    }

    /**
     * Gives every traffic light a readable name from the streets that lead to it (see {@link TrafficLightNames}).
     */
    private void nameTrafficLights(RoadNetwork network) {
        Map<String, String> streetOfEdge = new HashMap<>();
        Map<String, List<String>> streetsByLight = new LinkedHashMap<>();
        for (TrafficLightWrapper tls : network.getTrafficLights().values()) {
            List<String> streets = new ArrayList<>();
            for (String lane : tls.getControlledLanes()) {
                int underscore = lane.lastIndexOf('_');
                if (lane.startsWith(":") || underscore <= 0) continue;
                streets.add(streetOfEdge.computeIfAbsent(lane.substring(0, underscore), this::streetName));
            }
            streetsByLight.put(tls.getId(), streets);
        }
        TrafficLightNames.assign(streetsByLight)
                .forEach((id, name) -> network.getTrafficLights().get(id).setDisplayName(name));
    }

    /** The street name of an edge ("name" in the network file), empty if it has none. */
    private String streetName(String edgeId) {
        try {
            Object name = conn.do_job_get(streetNameQuery(edgeId));
            return name == null ? "" : name.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** TraaS has no command for the street name, so the TraCI query is built directly. */
    static SumoCommand streetNameQuery(String edgeId) {
        return new SumoCommand(Constants.CMD_GET_EDGE_VARIABLE, Constants.VAR_NAME, edgeId,
                Constants.RESPONSE_GET_EDGE_VARIABLE, Constants.TYPE_STRING);
    }

    /**
     * Loads the outline of every junction, so the map can draw intersections as closed areas.
     */
    private void loadJunctionShapes(RoadNetwork network) {
        try {
            for (String id : (SumoStringList) conn.do_job_get(Junction.getIDList())) {
                SumoGeometry shape = (SumoGeometry) conn.do_job_get(Junction.getShape(id));
                if (shape != null && shape.coords != null && shape.coords.size() >= 3) {
                    network.getJunctionShapes().add(MapShape.of(id, "junction", shape.coords, true));
                }
            }
        } catch (Exception e) {
            log.log(Level.WARNING, "Could not load junction shapes: " + e.getMessage(), e);
        }
    }

    /**
     * Loads polygons from the scenario's additional files (e.g. buildings and parks from OpenStreetMap).
     * Scenarios without polygons simply have none.
     */
    private void loadPolygons(RoadNetwork network) {
        try {
            for (String id : (SumoStringList) conn.do_job_get(Polygon.getIDList())) {
                SumoGeometry shape = (SumoGeometry) conn.do_job_get(Polygon.getShape(id));
                if (shape == null || shape.coords == null || shape.coords.size() < 2) continue;
                String type = (String) conn.do_job_get(Polygon.getType(id));
                // Polygon.getFilled does not decode with current SUMO versions (type mismatch in TraaS),
                // so closed outlines are treated as areas and open ones as lines
                network.getPolygons().add(MapShape.of(id, type, shape.coords, isClosed(shape)));
            }
            // draw large areas (parks, water) below buildings
            network.getPolygons().sort(Comparator.comparingInt(NetworkLoader::drawOrder));
            log.info("Loaded " + network.getJunctionShapes().size() + " junction shapes and "
                    + network.getPolygons().size() + " polygons.");
        } catch (Exception e) {
            log.log(Level.WARNING, "Could not load polygons: " + e.getMessage(), e);
        }
    }

    private static boolean isClosed(SumoGeometry shape) {
        SumoPosition2D first = shape.coords.get(0);
        SumoPosition2D last = shape.coords.get(shape.coords.size() - 1);
        return shape.coords.size() >= 3 && Math.hypot(first.x - last.x, first.y - last.y) < 0.01;
    }

    static int drawOrder(MapShape shape) {
        String type = shape.type();
        if (type.startsWith("building")) return 2;
        if (type.startsWith("water") || type.startsWith("natural.water") || type.startsWith("waterway")) return 1;
        return 0;
    }

    /**
     * Loads static map data (lanes, edges, traffic lights) from SUMO
     * Filters edges to identify those valid for passenger cars to prevent spawning errors
     */
    private void loadMapData(RoadNetwork network) {
        try {
            log.info("Loading map structure and permissions...");
            SumoStringList laneIds = (SumoStringList) conn.do_job_get(Lane.getIDList());
            Set<String> safeEdgeSet = new HashSet<>();

            for (String laneId : laneIds) {
                // Add all lanes so the map looks complete
                network.getMapEdges().add(new EdgeWrapper(laneId, conn));

                // Filter for drivable edges (exclude internal lanes starting with ":")
                if (!laneId.startsWith(":")) {
                    try {
                        // Get allowed and disallowed vehicle classes
                        SumoStringList allowed = (SumoStringList) conn.do_job_get(Lane.getAllowed(laneId));
                        SumoStringList disallowed = (SumoStringList) conn.do_job_get(Lane.getDisallowed(laneId));

                        // A lane is valid if 'passenger' is allowed OR list is empty (all allowed)
                        // AND 'passenger' is not explicitly in the disallowed list
                        boolean isAllowed = allowed.isEmpty() || allowed.contains("passenger");
                        boolean isNotForbidden = disallowed == null || !disallowed.contains("passenger");

                        if (isAllowed && isNotForbidden) {
                            // Convert lane ID (e.g., "edge1_0") to edge ID ("edge1")
                            String edgeId = laneId.substring(0, laneId.lastIndexOf('_'));
                            safeEdgeSet.add(edgeId);
                        }
                    } catch (Exception e) {
                        // Ignore permission read errors for specific lanes
                    }
                }
            }

            // Update the cache of drivable edges
            List<String> drivableEdges = network.getDrivableEdges();
            drivableEdges.addAll(safeEdgeSet);
            Collections.sort(drivableEdges);

            // Validate edges to prevent runtime crashes during spawning
            validateNetwork(drivableEdges);

            // Load Traffic Lights
            SumoStringList tlsIds = (SumoStringList) conn.do_job_get(Trafficlight.getIDList());
            for (String id : tlsIds) {
                network.getTrafficLights().put(id, new TrafficLightWrapper(id, conn));
            }

            nameTrafficLights(network);

            log.info("Map Init Complete: " + network.getMapEdges().size() + " visual lanes | " + drivableEdges.size() + " spawnable edges.");

        } catch (Exception e) {
            log.log(Level.SEVERE, "Error loading map data: " + e.getMessage(), e);
        }
    }

    /**
     * Validates all potentially drivable edges by attempting to calculate a route.
     * Removes edges where SUMO cannot find a path (isolated roads), preventing future crashes.
     */
    private void validateNetwork(List<String> drivableEdges) {
        log.info("Validating network topology (this may take a moment)...");
        Iterator<String> it = drivableEdges.iterator();
        int removed = 0;

        while (it.hasNext()) {
            String edge = it.next();
            try {
                // Testing to see if edge can be routed to itself
                // If SUMO throws an error here, the edge is unusable for spawning
                conn.do_job_get(Simulation.findRoute(edge, edge, "DEFAULT_VEHTYPE", 0.0, 0));
            } catch (Exception e) {
                it.remove();
                removed++;
            }
        }
        log.info("Network Validation Finished: Removed " + removed + " broken/isolated edges.");
    }

    // helper to calculate bounds if sumo returns geometry
    private static void calculateBoundsFromGeometry(SumoGeometry geom, RoadNetwork network) {
        if (geom.coords == null || geom.coords.isEmpty()) return;
        double minX = Double.MAX_VALUE; double minY = Double.MAX_VALUE;
        double maxX = Double.MIN_VALUE; double maxY = Double.MIN_VALUE;
        for (SumoPosition2D pos : geom.coords) {
            if (pos.x < minX) minX = pos.x; if (pos.y < minY) minY = pos.y;
            if (pos.x > maxX) maxX = pos.x; if (pos.y > maxY) maxY = pos.y;
        }
        network.setBounds(minX, minY, maxX, maxY);
    }
}
