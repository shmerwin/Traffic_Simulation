package controller;

import javafx.scene.paint.Color;
import model.VehicleWrapper;

/**
 * Central filter logic used by the map, the statistics panel and the exports.
 */
public class VehicleFilter {

    private final RoadNetwork network;
    private volatile String activeFilter = "All";

    public VehicleFilter(RoadNetwork network) {
        this.network = network;
    }

    public void setActiveFilter(String filter) {
        this.activeFilter = (filter == null) ? "All" : filter;
    }

    public String getActiveFilter() {
        return activeFilter;
    }

    public boolean matches(VehicleWrapper car) {
        String activeFilter = this.activeFilter;
        if (activeFilter == null || activeFilter.equals("All")) return true;

        Color c = car.getColor();
        if (c == null) return false;

        double r = c.getRed();
        double g = c.getGreen();
        double b = c.getBlue();

        switch (activeFilter) {
            case "Red Vehicles" -> {
                return r > 0.5 && r > g && r > b;
            }
            case "Blue Vehicles" -> {
                return b > 0.5 && b > r && b > g;
            }
            case "Green Vehicles" -> {
                return g > 0.4 && g > r && g > b;
            }
            case "Yellow Vehicles" -> {
                return r > 0.5 && g > 0.5 && b < 0.6;
            }
            case "White Vehicles" -> {
                return r > 0.7 && g > 0.7 && b > 0.7;
            }
            case "Black Vehicles" -> {
                return r < 0.3 && g < 0.3 && b < 0.3;
            }
        }

        // Speed Filter
        if (activeFilter.startsWith("Fast Vehicles")) {
            return car.getSpeed() * 3.6 >= 40.0;
        }
        if (activeFilter.startsWith("Slow/Stopped")) {
            return car.getSpeed() * 3.6 < 5.0;
        }

        // Position Filter
        double midY = network.getMapMinY() + (network.getMapHeight() / 2.0);

        if (activeFilter.startsWith("North Side")) {
            return car.getY() > midY;
        }
        if (activeFilter.startsWith("South Side")) {
            return car.getY() <= midY;
        }

        return true;
    }
}
