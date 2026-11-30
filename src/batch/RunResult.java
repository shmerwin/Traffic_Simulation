package batch;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Result of one batch run (one map, strategy and seed).
 */
public record RunResult(String map, String strategy, long seed, double scale, int durationSeconds,
                        TripStatistics trips, double wallTimeSeconds) {

    /** Arrived vehicles per hour of simulated time. */
    public double throughputPerHour() {
        return trips.arrived() * 3600.0 / durationSeconds;
    }

    /**
     * Column name to formatted value, in output order. Shared by the CSV and JSON writers.
     */
    public Map<String, Object> columns() {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("map", map);
        c.put("strategy", strategy);
        c.put("seed", seed);
        c.put("scale", scale);
        c.put("duration_s", durationSeconds);
        c.put("departed", trips.departed());
        c.put("arrived", trips.arrived());
        c.put("unfinished", trips.unfinished());
        c.put("throughput_veh_per_h", round(throughputPerHour()));
        c.put("mean_travel_time_s", round(trips.meanTravelTime()));
        c.put("mean_waiting_time_s", round(trips.meanWaitingTime()));
        c.put("mean_stops", round(trips.meanStops()));
        c.put("mean_time_loss_s", round(trips.meanTimeLoss()));
        c.put("mean_depart_delay_s", round(trips.meanDepartDelay()));
        c.put("wall_time_s", round(wallTimeSeconds));
        return c;
    }

    private static Number round(double value) {
        return Double.parseDouble(String.format(Locale.US, "%.3f", value));
    }
}
