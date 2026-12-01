package controller;

import de.tudresden.sumo.cmd.Simulation;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.cmd.Vehicletype;
import de.tudresden.sumo.objects.SumoStringList;
import javafx.application.Platform;
import model.EdgeWrapper;
import model.MapShape;
import model.TrafficLightWrapper;
import model.VehicleWrapper;
import strategy.TrafficLightStrategies;
import strategy.TrafficLightStrategy;
import traci.TraciConnection;
import traci.TraciConnectionFactory;
import view.FxMainFrame;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The core controller of the application and the single entry point for the GUI.
 * It wires the parts of the simulation together and keeps the public API the views rely on:
 * <ul>
 *     <li>{@link SimulationRunner} – TraCI connection and simulation loop</li>
 *     <li>{@link NetworkLoader} / {@link RoadNetwork} – static map data</li>
 *     <li>{@link VehicleSpawner} – vehicle injection and stress test</li>
 *     <li>{@link AdaptiveTrafficLightLogic} – traffic lights in auto mode</li>
 *     <li>{@link SimulationStatistics} / {@link VehicleFilter} – dashboard values</li>
 *     <li>{@link ReportExporter} – CSV and PDF reports</li>
 * </ul>
 */
public class SimulationController {

    private static final Logger log = Logger.getLogger(SimulationController.class.getName());

    // use ConcurrentHashMap to prevent crashes when gui reads while sim thread writes
    private final Map<String, VehicleWrapper> activeVehicles = new ConcurrentHashMap<>();

    // lock object to synchronize all traci communication
    private final Object traciLock = new Object();

    private final RoadNetwork network = new RoadNetwork();
    private final VehicleFilter filter = new VehicleFilter(network);
    private final SimulationStatistics statistics = new SimulationStatistics(filter);
    private final AdaptiveTrafficLightLogic adaptiveLogic = new AdaptiveTrafficLightLogic();
    private final ReportExporter reportExporter = new ReportExporter();
    private final SimulationRunner runner;
    private VehicleSpawner spawner;

    // Simulation configuration
    private final String sumo;
    private volatile String config;

    private volatile boolean isAutoMode = true;

    /** Traffic light control that can be chosen in the GUI; "adaptive" is the original auto mode. */
    public static final List<String> SIGNAL_MODES = List.of("adaptive", "fixed", "actuated", "rl");
    private volatile String signalMode = "adaptive";
    // requested by the GUI, applied by the simulation thread before the next control step
    private volatile String requestedSignalMode;
    // strategy for every mode except "adaptive", which keeps using adaptiveLogic
    private TrafficLightStrategy strategy;
    // true while a GUI refresh is waiting in the JavaFX queue
    private final AtomicBoolean refreshQueued = new AtomicBoolean(false);
    private final Map<String, String> streetNames = new ConcurrentHashMap<>();
    private final RoadClosures roadClosures = new RoadClosures();

    // View & Navigation
    private FxMainFrame view;
    private final Random random = new Random();

    /**
     * Creates the controller instance
     * @param sumo Path to the SUMO executable (sumo-gui or sumo)
     * @param config Path to the .sumocfg configuration file
     * */
    public SimulationController(String sumo, String config) {
        this(sumo, config, TraciConnectionFactory.sumo());
    }

    /**
     * Creates the controller with a custom connection factory (used by tests).
     */
    public SimulationController(String sumo, String config, TraciConnectionFactory connectionFactory) {
        this.sumo = sumo;
        this.config = config;
        this.runner = new SimulationRunner(connectionFactory, traciLock);
    }

    /**
     * connects the view to the controller
     * @param view the mainframe
     */
    public void setView(FxMainFrame view) {
        this.view = view;
    }

    /**
     * Establishes the connection to the SUMO server and initializes the simulation
     * Starts the background thread that drives the simulation loop
     */
    public void startConnection() throws SimulationException {
        try {
            if (runner.getConnection() == null) {
                TraciConnection conn = runner.connect(sumo, config);

                // Synchronized block to ensure data integrity during initial load
                synchronized (traciLock) {
                    new NetworkLoader(conn).loadInto(network);
                }
                spawner = new VehicleSpawner(conn, traciLock, network.getDrivableEdges(), activeVehicles, random);

                // Start the simulation loop in a background thread
                runner.startLoop(this::afterStep, this::refreshView);
                log.info("Simulation started successfully.");
            }
        } catch (Exception e) {
            log.log(Level.SEVERE, "Fatal error starting SUMO connection: " + e.getMessage(), e);
            throw new SimulationException("Could not start SUMO. Check path or config file.", e);
        }
    }

    /**
     * Work done after every simulation step (the TraCI lock is held):
     * synchronizes data with the internal model, calculates statistics and runs the traffic light logic.
     */
    void afterStep(TraciConnection conn, long step) throws Exception {
        // Fetch Logic & Data
        refreshData(conn);
        int arrived = ((Number) conn.do_job_get(Simulation.getArrivedNumber())).intValue();
        statistics.update(activeVehicles.values(), arrived);

        // Execute Traffic Logic (e.g. adaptive lights)
        String requested = requestedSignalMode;
        if (requested != null) {
            requestedSignalMode = null;
            applySignalMode(conn, requested);
        }
        if (isAutoMode) {
            if (strategy == null) {
                adaptiveLogic.apply(network.getTrafficLights().values());
            } else {
                double simTime = ((Number) conn.do_job_get(Simulation.getTime())).doubleValue();
                strategy.control(conn, network.getTrafficLights().values(), simTime);
            }
        }

        // Console Logging
        if (step % 100 == 0) {
            log.info("Step " + step + ": Active Vehicles: " + activeVehicles.size());
        }
    }

    /**
     * Switches the traffic light control. Called from the GUI; the change happens in the simulation thread
     * before the next control step.
     * @param mode one of {@link #SIGNAL_MODES}
     */
    public void setSignalMode(String mode) {
        if (!SIGNAL_MODES.contains(mode)) throw new IllegalArgumentException("Unknown signal mode " + mode);
        requestedSignalMode = mode;
    }

    public String getSignalMode() {
        return signalMode;
    }

    /**
     * Every traffic light is put back to the normal timing of its current phase first: actuated and RL hold
     * green phases open on their own, and that hold would otherwise stay after switching to another mode.
     */
    private void applySignalMode(TraciConnection conn, String mode) {
        if (mode.equals(signalMode)) return;
        try {
            TrafficLightStrategy next = mode.equals("adaptive") ? null : TrafficLightStrategies.create(mode);
            for (TrafficLightWrapper tls : network.getTrafficLights().values()) {
                if (tls.getNumPhases() > 0) {
                    conn.do_job_set(Trafficlight.setPhase(tls.getId(), tls.getCurrentPhase()));
                }
            }
            if (next != null) next.init(conn, network.getTrafficLights().values());
            strategy = next;
            signalMode = mode;
            log.info("Traffic light control switched to " + mode);
        } catch (Exception e) {
            log.log(Level.WARNING, "Could not switch traffic light control to " + mode + ": " + e.getMessage(), e);
        }
    }

    /**
     * Asks the GUI to redraw. If the previous request has not been handled yet, no second one is queued:
     * the pending refresh already shows the newest state. Without this, a slow redraw lets requests pile up
     * in the JavaFX queue and the window lags further and further behind the simulation.
     */
    private void refreshView() {
        if (view != null && refreshQueued.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                refreshQueued.set(false);
                view.refresh();
            });
        }
    }

    /**
     * Synchronizes the state of vehicles and traffic lights from SUMO to Java
     */
    private void refreshData(TraciConnection conn) throws Exception {
        // Get list of all currently active vehicle IDs
        SumoStringList vIds = (SumoStringList) conn.do_job_get(Vehicle.getIDList());

        // Add new vehicles
        for (String id : vIds) {
            if (!activeVehicles.containsKey(id)) {
                activeVehicles.put(id, new VehicleWrapper(id, conn));
            }
        }

        // Remove vehicles that have left the simulation
        // retainAll keeps only keys that are present in vIds
        activeVehicles.keySet().retainAll(vIds);

        // Update data for all active vehicles (Position, Speed, etc.)
        for (VehicleWrapper car : activeVehicles.values()) {
            car.updateData();
        }

        // Update status for all loaded traffic lights (Red/Green state)
        for (TrafficLightWrapper tls : network.getTrafficLights().values()) {
            tls.updateData();
        }
    }

    /**
     * adds a new vehicle to sumo safely
     * spawns a thread to avoid blocking the GUI
     */
    public void spawnVehicle(String id, String type, String selection, javafx.scene.paint.Color color, double speed) {
        if (runner.getConnection() == null) return;
        new Thread(() -> spawner.spawn(id, type, selection, color, speed)).start();
    }

    /**
     * Starts a stress test by spawning 50 vehicles.
     * Uses a single thread for the batch to minimize overhead.
     */
    public void startStressTest(String selectedEdge, javafx.scene.paint.Color color) {
        if (!runner.isRunning()) return;

        new Thread(() -> {
            log.info("Starting Stress Test (50 Cars) on edge: " + selectedEdge);
            long batchId = System.currentTimeMillis();

            for (int i = 0; i < 50; i++) {
                String id = "stress_" + batchId + "_" + i;

                spawner.spawn(id, "DEFAULT_VEHTYPE", selectedEdge, color, 5.0);
                try { Thread.sleep(50); } catch (InterruptedException e) {}
            }

            Platform.runLater(() -> {
                if (view != null) { view.refresh();}
            });

            log.info("Stress Test Injection Loop Finished.");
        }).start();
    }

    /**
     * Central filter logic used by both GUI and Exports.
     */
    public boolean matchesFilter(VehicleWrapper car) {
        return filter.matches(car);
    }

    /**
     * Takes a consistent snapshot of the values shown in the reports.
     */
    private ReportExporter.Snapshot snapshot() {
        // Take a quick snapshot under lock, then write to disk without holding TraCI lock.
        synchronized (traciLock) {
            long start = runner.getSimulationStartWallTimeMs();
            long now = System.currentTimeMillis();
            long runtimeSeconds = (start > 0) ? Math.max(0, (now - start) / 1000) : 0;

            return new ReportExporter.Snapshot(
                    DateTimeFormatter.ISO_INSTANT.format(Instant.now()),
                    sumo,
                    config,
                    runner.getCurrentStep(),
                    filter.getActiveFilter(),
                    statistics.countMatching(activeVehicles.values()),
                    statistics.getCurrentAvgSpeed(),
                    statistics.getSpeedHistory(),
                    network.getTrafficLights().size(),
                    runtimeSeconds);
        }
    }

    /**
     * Export a CSV report (one file) containing Summary (key,value) and Speed history (index,avg_speed_kmh)
     */
    public void exportCsvReport(File file) throws IOException {
        if (file == null) throw new IllegalArgumentException("file is null");
        reportExporter.writeCsv(file, snapshot());
    }

    public void exportPdfReport(File file) throws IOException {
        if (file == null) throw new IllegalArgumentException("file is null");
        reportExporter.writePdf(file, snapshot());
    }

    public void stop() {
        runner.stop();
    }

    // control methods for the gui
    public void play() throws SimulationException {
        if (runner.getConnection() == null) startConnection();
        runner.resume();
    }

    public void pause() {
        runner.pause();
    }

    /**
     * Closes a road for all vehicles except emergency vehicles, e.g. to simulate an accident.
     * Vehicles plan their routes again and drive around it.
     */
    public void closeRoad(String edgeId) {
        changeRoad(edgeId, true);
    }

    /** Opens a closed road again. */
    public void reopenRoad(String edgeId) {
        changeRoad(edgeId, false);
    }

    public boolean isRoadClosed(String edgeId) {
        return roadClosures.isClosed(edgeId);
    }

    public java.util.Set<String> getClosedRoads() {
        return roadClosures.getClosedEdges();
    }

    private void changeRoad(String edgeId, boolean close) {
        TraciConnection conn = runner.getConnection();
        if (conn == null || edgeId == null || edgeId.startsWith(":")) return;
        List<String> lanes = new ArrayList<>();
        for (EdgeWrapper lane : network.getMapEdges()) {
            int underscore = lane.getId().lastIndexOf('_');
            if (underscore > 0 && lane.getId().substring(0, underscore).equals(edgeId)) lanes.add(lane.getId());
        }
        synchronized (traciLock) {
            try {
                if (close) roadClosures.close(conn, edgeId, lanes, activeVehicles.keySet());
                else roadClosures.reopen(conn, edgeId, activeVehicles.keySet());
            } catch (Exception e) {
                log.log(Level.WARNING, "Could not " + (close ? "close" : "reopen") + " road " + edgeId, e);
            }
        }
        if (view != null) Platform.runLater(view::refresh);
    }

    /** Maps that come with the project: name shown in the GUI -> SUMO configuration. */
    public static final Map<String, String> SCENARIOS = scenarios();

    private static Map<String, String> scenarios() {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        m.put("Frankfurt (city)", "sumofiles/frankfurt/frankfurt_city.sumocfg");
        m.put("Offenbach", "sumofiles/offenbach/offenbach.sumocfg");
        m.put("Langen", "sumofiles/langen/langen.sumocfg");
        m.put("Single intersection", "sumofiles/intersection/intersection.sumocfg");
        return java.util.Collections.unmodifiableMap(m);
    }

    /**
     * Stops the running simulation (if any), forgets all data of the current map and remembers the new
     * configuration. The new map is loaded with the next "Play".
     */
    public void loadScenario(String configFile) throws InterruptedException {
        runner.shutdown();
        synchronized (traciLock) {
            network.clear();
            activeVehicles.clear();
            statistics.clear();
            streetNames.clear();
            roadClosures.clear();
            // the chosen signal mode is applied again to the new map
            requestedSignalMode = signalMode.equals("adaptive") ? null : signalMode;
            signalMode = "adaptive";
            strategy = null;
            spawner = null;
            config = configFile;
        }
        log.info("Scenario changed to " + configFile);
        if (view != null) Platform.runLater(view::refresh);
    }

    /** Advances the paused simulation by exactly one step. */
    public void stepOnce() {
        runner.stepOnce();
    }

    /**
     * The edges a vehicle still has to drive, starting with the one it is on.
     * @return an empty list if the vehicle is unknown
     */
    public List<String> getRemainingRoute(String vehicleId) {
        TraciConnection conn = runner.getConnection();
        if (conn == null) return List.of();
        synchronized (traciLock) {
            try {
                List<String> route = new ArrayList<>((SumoStringList) conn.do_job_get(Vehicle.getRoute(vehicleId)));
                int index = ((Number) conn.do_job_get(Vehicle.getRouteIndex(vehicleId))).intValue();
                return index > 0 && index < route.size() ? route.subList(index, route.size()) : route;
            } catch (Exception e) {
                return List.of();
            }
        }
    }

    /**
     * Street name of an edge from the network file, empty if it has none. Names are asked once and remembered.
     */
    public String getStreetName(String edgeId) {
        if (edgeId == null || edgeId.isEmpty() || edgeId.startsWith(":")) return "";
        return streetNames.computeIfAbsent(edgeId, id -> {
            TraciConnection conn = runner.getConnection();
            if (conn == null) return "";
            synchronized (traciLock) {
                try {
                    Object name = conn.do_job_get(NetworkLoader.streetNameQuery(id));
                    return name == null ? "" : name.toString();
                } catch (Exception e) {
                    return "";
                }
            }
        });
    }

    // various getters and setters start here

    public void setSpeedMultiplier(int value) {
        runner.setSpeedMultiplier(value);
    }

    // getters for lists
    public List<String> getRouteList() {
        List<String> list = new ArrayList<>();
        list.add("Random Route");
        list.addAll(network.getDrivableEdges());
        return list;
    }

    public List<String> getVehicleTypeList() {
        try {
            synchronized (traciLock) {
                return new ArrayList<>((SumoStringList) runner.getConnection().do_job_get(Vehicletype.getIDList()));
            }
        } catch (Exception e) { return new ArrayList<>(); }
    }

    /**
     * method to display TravelTimeChart
     */
    public int[] getTravelTimeBins() {
        return statistics.travelTimeBins(activeVehicles.values());
    }

    /**
     * Calculates density. Fixed to use drivable edges only.
     */
    public int[] getEdgeDensityBins() {
        return statistics.edgeDensityBins(activeVehicles.values(), network.getDrivableEdges());
    }

    public void setActiveFilter(String filter) {
        this.filter.setActiveFilter(filter);
        if (view != null) Platform.runLater(view::refresh);
    }

    public String getActiveFilter() {
        return filter.getActiveFilter();
    }

    /** Switches a traffic light to its next phase (from the GUI, so the TraCI lock is taken). */
    public void nextTrafficLightPhase(String tlsId) {
        if (runner.getConnection() == null) return;
        synchronized (traciLock) {
            TrafficLightWrapper tls = network.getTrafficLights().get(tlsId);
            if (tls != null) tls.nextPhase();
        }
    }

    public void setTrafficLightPhaseDuration(String tlsId, double seconds) {
        if (runner.getConnection() == null) return;
        synchronized (traciLock) {
            TrafficLightWrapper tls = network.getTrafficLights().get(tlsId);
            if (tls != null) tls.setPhaseDuration(seconds);
        }
    }

    // getters
    public double getMapWidth() { return network.getMapWidth(); }
    public double getMapHeight() { return network.getMapHeight(); }
    public double getMapMaxX() { return network.getMapMaxX(); }
    public double getMapMinX() { return network.getMapMinX(); }
    public double getMapMaxY() { return network.getMapMaxY(); }
    public double getMapMinY() { return network.getMapMinY(); }
    public boolean isPaused() {
        return runner.isPaused();
    }
    public double getCurrentAvgSpeed() { return statistics.getCurrentAvgSpeed(); }
    public List<Double> getSpeedHistory() { return statistics.getSpeedHistory(); }
    public List<Integer> getWaitingHistory() { return statistics.getWaitingHistory(); }
    public List<Integer> getThroughputHistory() { return statistics.getThroughputHistory(); }

    /** Vehicles per edge slower than 7 km/h (stop-and-go or standing), respecting the active filter. */
    public Map<String, Integer> getCongestion() {
        return statistics.slowVehiclesPerEdge(activeVehicles.values(), 2.0);
    }
    public List<EdgeWrapper> getMapEdges() { return network.getMapEdges(); }
    public List<MapShape> getJunctionShapes() { return network.getJunctionShapes(); }
    public List<MapShape> getPolygons() { return network.getPolygons(); }
    public long getCurrentStep() { return runner.getCurrentStep(); }
    public String getConfigFile() { return config; }
    public boolean isConnected() { return runner.getConnection() != null && runner.isRunning(); }
    public Map<String, VehicleWrapper> getActiveVehicles() { return activeVehicles; }
    public Map<String, TrafficLightWrapper> getTrafficLights() { return network.getTrafficLights(); }
}
