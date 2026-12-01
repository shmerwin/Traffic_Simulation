package model;

import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoColor;
import de.tudresden.sumo.objects.SumoPosition2D;
import de.tudresden.sumo.subscription.SubscribtionVariable;
import traci.TraciConnection;

import javafx.scene.paint.Color;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Wrapper for a vehicle in the sumo connection
 * Uses traas commands for getting our own
 */
public class VehicleWrapper {

    private static final Logger log = Logger.getLogger(VehicleWrapper.class.getName());

    private final String id;
    private final TraciConnection conn;
    private double x, y, angle, speed;
    private double length, width;
    private Color color;
    private String type;
    private String currentRoadId = "";

    private final long spawnTime;
    // true once SUMO sends position, angle, speed and road with every step (see subscribe())
    private boolean subscribed;

    /**
     * Instanciates a new VehicleWrapper object
     * @param id The id of the vehicle in sumo
     * @param conn The connection to sumo
     */
    public VehicleWrapper(String id, TraciConnection conn) {
        this.id = id;
        this.conn = conn;
        this.spawnTime = System.currentTimeMillis();
        fetchStaticData();
        subscribe();
    }

    /**
     * Methode to retrieve and assign color,length and width of the vehicle from sumo
     * in case of communication failure default values are set.
     */
    private void fetchStaticData() {
        try {
            SumoColor sc = (SumoColor) conn.do_job_get(Vehicle.getColor(id));
            // TraaS stores the channels as signed bytes, so 255 arrives as -1
            int r = RGBLimiter(sc.r & 0xFF); int g = RGBLimiter(sc.g & 0xFF); int b = RGBLimiter(sc.b & 0xFF);
            this.color = Color.rgb(r, g, b);
            this.length = (double) conn.do_job_get(Vehicle.getLength(id));
            this.width = (double) conn.do_job_get(Vehicle.getWidth(id));
            this.type = (String) conn.do_job_get(Vehicle.getTypeID(id));
        } catch (Exception e) {
            log.log(Level.WARNING, "Failed to fetch static data for vehicle " + id, e);
            this.color = Color.YELLOW;
            this.length = 5.0; this.width = 2.0;
            this.type = "Unknown";
        }
    }

    /**
     * Method to limit RGB values to 255
     * @param val value for RGB
     * @return an RGB value that does not exceed 255
     */
    private int RGBLimiter(int val) { return Math.max(0, Math.min(255, val)); }

    /**
     * Subscribes to the values read in updateData(), so they arrive with each simulation step
     * instead of four separate queries. Fails for vehicles that are not inserted yet; then the
     * next update tries again and the values are queried directly meanwhile.
     */
    private void subscribe() {
        try {
            conn.subscribe(SubscribtionVariable.vehicle, id,
                    Constants.VAR_POSITION, Constants.VAR_ANGLE, Constants.VAR_SPEED, Constants.VAR_ROAD_ID);
            subscribed = true;
        } catch (Exception e) {
            subscribed = false;
        }
    }

    /**
     * Method to retrieve the position and speed of the vehicle
     */
    public void updateData() {
        if (!subscribed) subscribe();
        try {
            SumoPosition2D pos = (SumoPosition2D) conn.do_job_get(Vehicle.getPosition(id));
            this.x = pos.x;
            this.y = pos.y;
            this.angle = (double) conn.do_job_get(Vehicle.getAngle(id));
            this.speed = (double) conn.do_job_get(Vehicle.getSpeed(id));

            this.currentRoadId = (String) conn.do_job_get(Vehicle.getRoadID(id));

        } catch (Exception e) {
            log.log(Level.WARNING, "Failed to update data for vehicle " + id, e);
        }
    }

    /**
     * Sets the color of the vehicle.
     * Converts color to SUMO color.
     * @param fxColor The new color (JavaFX).
     */
    public void setColor(Color fxColor) {
        // Update local color immediately to ensure UI consistency
        this.color = fxColor;

        try {
            // JavaFX uses 0.0-1.0, SUMO requires 0-255
            int r = (int) (fxColor.getRed() * 255);
            int g = (int) (fxColor.getGreen() * 255);
            int b = (int) (fxColor.getBlue() * 255);

            SumoColor sc = new SumoColor(r, g, b, 255);
            conn.do_job_set(Vehicle.setColor(id, sc));

        } catch (Exception e) {
            // Log warning but allow execution to continue if vehicle is pending insertion
            log.warning("Sumo color update deferred for " + id + " (Vehicle might be pending/queued)");
        }
    }

    /**
     * Sets the vehicle speed manually.
     * @param speedMs is the speed in m/s.
     */
    public void setSpeed(double speedMs) {
        try {
            conn.do_job_set(Vehicle.setSpeed(id, speedMs));
            this.speed = speedMs;
        } catch (Exception e) {
            log.log(Level.WARNING, "Could not set speed for vehicle " + id, e);
        }
    }
    /**
     * method to get the traveltime in seconds
     */
    public long getTravelTimeSeconds() {
        return (System.currentTimeMillis() - spawnTime) / 1000;
    }

    public String getId() { return id;}
    public double getX() { return x; }
    public double getY() { return y; }
    public double getAngle() { return angle; }
    public double getSpeed() { return speed; }
    public double getLength() { return length; }
    public double getWidth() { return width; }
    public Color getColor() { return color; }
    public String getType() { return type; }

    /**
     * Method for seeing on which road which car is
     * @return the edge of the specific car
     */
    public String getRoadId() {
        return currentRoadId;
    }
}