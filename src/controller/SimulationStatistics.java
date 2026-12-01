package controller;

import model.VehicleWrapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Real-time statistics for the dashboard: running average speed, travel time and edge density bins.
 * All values respect the active {@link VehicleFilter}.
 */
public class SimulationStatistics {

    private final VehicleFilter filter;

    // history for the statistics panel
    private final List<Double> speedHistory = new ArrayList<>();
    private volatile double currentAvgSpeed = 0.0;
    private final int maxHistoryPoints = 200;

    // vehicles standing still (as SUMO counts them for waiting time) and arrivals per minute, over time
    private final List<Integer> waitingHistory = new ArrayList<>();
    private final List<Integer> throughputHistory = new ArrayList<>();
    private final java.util.ArrayDeque<Integer> arrivalsLastMinute = new java.util.ArrayDeque<>();
    private int arrivalsInWindow = 0;
    static final int STEPS_PER_MINUTE = 60;
    static final double HALTING_SPEED = 0.1; // m/s, SUMO's threshold for "halting"

    public SimulationStatistics(VehicleFilter filter) {
        this.filter = filter;
    }

    /**
     * Updates the running average speed history based on the active filter.
     */
    public void update(Collection<VehicleWrapper> vehicles) {
        update(vehicles, 0);
    }

    /**
     * Updates all histories after a simulation step.
     * @param arrived vehicles that reached their destination in this step (all vehicles, not filtered)
     */
    public void update(Collection<VehicleWrapper> vehicles, int arrived) {
        int waiting = 0;
        for (VehicleWrapper car : vehicles) {
            if (filter.matches(car) && car.getSpeed() < HALTING_SPEED) waiting++;
        }
        addCapped(waitingHistory, waiting);

        // rolling sum over the last minute of simulated time (one step = one second)
        arrivalsLastMinute.addLast(arrived);
        arrivalsInWindow += arrived;
        if (arrivalsLastMinute.size() > STEPS_PER_MINUTE) arrivalsInWindow -= arrivalsLastMinute.removeFirst();
        addCapped(throughputHistory, arrivalsInWindow);

        updateSpeed(vehicles);
    }

    private void addCapped(List<Integer> history, int value) {
        synchronized (history) {
            history.add(value);
            if (history.size() > maxHistoryPoints) history.remove(0);
        }
    }

    /**
     * Congestion per edge for the heat map: how many matching vehicles on the edge are slower than
     * {@code slowSpeed} (internal junction lanes are ignored).
     */
    public Map<String, Integer> slowVehiclesPerEdge(Collection<VehicleWrapper> vehicles, double slowSpeed) {
        Map<String, Integer> counts = new HashMap<>();
        for (VehicleWrapper car : vehicles) {
            String road = car.getRoadId();
            if (road == null || road.isEmpty() || road.startsWith(":") || !filter.matches(car)) continue;
            if (car.getSpeed() < slowSpeed) counts.merge(road, 1, Integer::sum);
        }
        return counts;
    }

    private void updateSpeed(Collection<VehicleWrapper> vehicles) {
        double totalSpeed = 0;
        int count = 0;

        // Iterate over all vehicles but only count those matching the filter
        for (VehicleWrapper car : vehicles) {
            if (filter.matches(car)) {
                totalSpeed += car.getSpeed();
                count++;
            }
        }
        if (count == 0) {
            currentAvgSpeed = 0.0;
        } else {
            // Convert m/s to km/h
            currentAvgSpeed = (totalSpeed / count) * 3.6;
        }

        speedHistory.add(currentAvgSpeed);
        // Keep history size fixed
        if (speedHistory.size() > maxHistoryPoints) {
            speedHistory.remove(0);
        }
    }

    /**
     * Travel time distribution for the chart: {@code <=30, <=60, <=120, <=300, >300} seconds.
     */
    public int[] travelTimeBins(Collection<VehicleWrapper> vehicles) {
        int[] bins = new int[5]; // <=30, <=60, <=120, <=300, >300

        for (VehicleWrapper car : vehicles) {

            if (!filter.matches(car)) continue;

            long time = car.getTravelTimeSeconds();
            if (time <= 30) bins[0]++;
            else if (time <= 60) bins[1]++;
            else if (time <= 120) bins[2]++;
            else if (time <= 300) bins[3]++;
            else bins[4]++;
        }
        return bins;
    }

    /**
     * Calculates density. Fixed to use drivable edges only.
     */
    public int[] edgeDensityBins(Collection<VehicleWrapper> vehicles, List<String> drivableEdges) {
        int[] bins = new int[6];
        Map<String, Integer> counts = new HashMap<>();

        for (VehicleWrapper v : vehicles) {
            if (!filter.matches(v)) continue;
            try {
                String roadId = v.getRoadId();
                if (roadId != null && !roadId.startsWith(":")) {
                    counts.merge(roadId, 1, Integer::sum);
                }
            } catch (Exception e) {}
        }

        for (String edgeId : drivableEdges) {
            int c = counts.getOrDefault(edgeId, 0);
            if (c == 0) bins[0]++;
            else if (c == 1) bins[1]++;
            else if (c == 2) bins[2]++;
            else if (c <= 5) bins[3]++;
            else if (c <= 10) bins[4]++;
            else bins[5]++;
        }
        return bins;
    }

    /** Number of vehicles that match the active filter. */
    public int countMatching(Collection<VehicleWrapper> vehicles) {
        int count = 0;
        for (VehicleWrapper car : vehicles) {
            if (filter.matches(car)) {
                count++;
            }
        }
        return count;
    }

    /** Forgets all values, e.g. when another map is loaded. */
    public void clear() {
        speedHistory.clear();
        synchronized (waitingHistory) { waitingHistory.clear(); }
        synchronized (throughputHistory) { throughputHistory.clear(); }
        arrivalsLastMinute.clear();
        arrivalsInWindow = 0;
        currentAvgSpeed = 0.0;
    }

    public double getCurrentAvgSpeed() { return currentAvgSpeed; }
    public List<Double> getSpeedHistory() { return new ArrayList<>(speedHistory); }
    public List<Integer> getWaitingHistory() { synchronized (waitingHistory) { return new ArrayList<>(waitingHistory); } }
    public List<Integer> getThroughputHistory() { synchronized (throughputHistory) { return new ArrayList<>(throughputHistory); } }
}
