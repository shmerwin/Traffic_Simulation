package controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Builds readable names for traffic lights from the names of the streets that lead to them,
 * e.g. "Zeil / Hasengasse" instead of a SUMO junction id like "cluster_2614_9709034162".
 */
public final class TrafficLightNames {

    /** At most this many street names are joined, longer names are hard to read in a list. */
    static final int MAX_STREETS = 3;

    private TrafficLightNames() {
    }

    /**
     * @param streetsByLight for every traffic light id the names of its incoming streets, in signal order
     *                       (may contain blanks and duplicates)
     * @return a unique display name for every traffic light id
     */
    public static Map<String, String> assign(Map<String, List<String>> streetsByLight) {
        // base name: distinct street names joined, or the id if no street has a name
        Map<String, String> base = new TreeMap<>();
        for (Map.Entry<String, List<String>> e : streetsByLight.entrySet()) {
            List<String> streets = new ArrayList<>();
            for (String street : e.getValue()) {
                if (street != null && !street.isBlank() && !streets.contains(street.trim())) {
                    streets.add(street.trim());
                }
            }
            base.put(e.getKey(), streets.isEmpty()
                    ? e.getKey()
                    : String.join(" / ", streets.subList(0, Math.min(MAX_STREETS, streets.size()))));
        }

        // several lights on the same streets (e.g. both ends of a long junction) get a number
        Map<String, Integer> seen = new HashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : base.entrySet()) { // sorted by id, so numbering is stable
            int n = seen.merge(e.getValue(), 1, Integer::sum);
            names.put(e.getKey(), n == 1 ? e.getValue() : e.getValue() + " (" + n + ")");
        }
        return names;
    }
}
