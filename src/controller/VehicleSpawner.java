package controller;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Route;
import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.cmd.Vehicletype;
import de.tudresden.sumo.objects.SumoStage;
import javafx.scene.paint.Color;
import model.VehicleWrapper;
import traci.TraciConnection;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Logger;

/**
 * Injects vehicles into the running simulation: picks a safe start edge, clamps the start speed
 * and generates a random route from that edge.
 */
public class VehicleSpawner {

    private static final Logger log = Logger.getLogger(VehicleSpawner.class.getName());

    private final TraciConnection conn;
    private final Object traciLock;
    private final List<String> drivableEdges;
    private final Map<String, VehicleWrapper> activeVehicles;
    private final Random random;

    public VehicleSpawner(TraciConnection conn, Object traciLock, List<String> drivableEdges,
                          Map<String, VehicleWrapper> activeVehicles, Random random) {
        this.conn = conn;
        this.traciLock = traciLock;
        this.drivableEdges = drivableEdges;
        this.activeVehicles = activeVehicles;
        this.random = random;
    }

    /**
     * Adds a vehicle to SUMO. Synchronized on the TraCI lock to ensure thread safety during batch operations.
     * @param selection an edge id, or "Random Route" for a random drivable edge
     */
    public void spawn(String id, String type, String selection, Color color, double startSpeed) {
        synchronized (traciLock) {
            try {
                String fromEdge = null;

                // picks a safe edge
                if (selection == null || selection.equals("Random Route") || selection.startsWith("!")) {
                    if (!drivableEdges.isEmpty()) {
                        fromEdge = drivableEdges.get(random.nextInt(drivableEdges.size()));
                    }
                } else if (drivableEdges.contains(selection)) {
                    fromEdge = selection;
                }

                if (fromEdge == null) {
                    log.warning("Cannot spawn: No drivable edge found for selection: " + selection);
                    return;
                }

                double safeSpeed = clampSpeed(fromEdge, type, startSpeed);

                String routeId = generateRouteFrom(id, fromEdge);

                if (routeId != null) {
                    double randomPos = 5.0 + (random.nextDouble() * 35.0);

                    conn.do_job_set(Vehicle.add(id, type, routeId, 0, randomPos, safeSpeed, (byte) 0));

                    VehicleWrapper newCar = new VehicleWrapper(id, conn);
                    newCar.setColor(color);

                    activeVehicles.put(id, newCar);

                    if (!id.startsWith("stress_")) {
                        log.info("Spawned " + id + " on " + fromEdge + " with speed " + safeSpeed + " m/s");
                    }
                } else {
                    log.warning("No path found from " + fromEdge);
                }

            } catch (Exception e) {
                // Catch errors to prevent thread death
                log.severe("Error spawning vehicle " + id + ": " + e.getMessage());
            }
        }
    }

    /**
     * safety clamp: the start speed may not exceed 1.5x the lane or vehicle type limit
     */
    double clampSpeed(String fromEdge, String type, double startSpeed) {
        double safeSpeed = startSpeed;
        try {
            String laneId = fromEdge + "_0";
            double laneMaxSpeed = (double) conn.do_job_get(Lane.getMaxSpeed(laneId));
            double typeMaxSpeed = (double) conn.do_job_get(Vehicletype.getMaxSpeed(type));

            double limit = Math.max(laneMaxSpeed, typeMaxSpeed) * 1.5;

            if (startSpeed > limit) {
                safeSpeed = limit;
                log.info("Speed " + startSpeed + " m/s too high. Clamped to safe limit: " + safeSpeed + " m/s");
            }
        } catch (Exception e) {
            if (startSpeed > 14.0) safeSpeed = 14.0;
        }
        return safeSpeed;
    }

    /**
     * helper to generate dynamic route
     * @return the id of the new route, or null if no route was found within a few attempts
     */
    String generateRouteFrom(String vehicleId, String fromEdge) throws Exception {
        if (drivableEdges.size() < 2) return null;

        int attempts = 0;
        int maxAttempts = 5;

        while (attempts < maxAttempts) {
            String toEdge = drivableEdges.get(random.nextInt(drivableEdges.size()));
            if (fromEdge.equals(toEdge)) { attempts++; continue; }

            try {
                Object result = conn.do_job_get(Simulation.findRoute(fromEdge, toEdge, "DEFAULT_VEHTYPE", -1.0, 0));
                if (result instanceof SumoStage stage) {
                    if (stage.edges != null && !stage.edges.isEmpty()) {
                        String newRouteId = "route_" + vehicleId + "_" + System.nanoTime();
                        conn.do_job_set(Route.add(newRouteId, stage.edges));
                        return newRouteId;
                    }
                }
            } catch (Exception e) {
                // route not found try next
            }
            attempts++;
        }
        return null;
    }
}
