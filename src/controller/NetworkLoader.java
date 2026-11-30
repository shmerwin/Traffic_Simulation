package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.objects.SumoBoundingBox;
import de.tudresden.sumo.objects.SumoGeometry;
import de.tudresden.sumo.objects.SumoPosition2D;
import de.tudresden.sumo.objects.SumoStringList;
import model.EdgeWrapper;
import model.TrafficLightWrapper;
import traci.TraciConnection;

import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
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
