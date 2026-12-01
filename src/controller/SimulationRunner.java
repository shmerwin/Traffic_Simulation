package controller;

import traci.TraciConnection;
import traci.TraciConnectionFactory;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns the TraCI connection lifecycle and the simulation loop thread.
 * Each step is executed while holding the TraCI lock; what happens after the time step
 * is delegated to a {@link StepHandler}.
 */
public class SimulationRunner {

    private static final Logger log = Logger.getLogger(SimulationRunner.class.getName());

    /**
     * Called after every simulation step while the TraCI lock is held.
     */
    @FunctionalInterface
    public interface StepHandler {
        void afterStep(TraciConnection conn, long step) throws Exception;
    }

    private final TraciConnectionFactory connectionFactory;
    private final Object traciLock;

    private volatile TraciConnection conn;
    private Thread simThread;

    // simulation state (volatile for visibility across threads)
    private volatile boolean isRunning = false;
    private volatile boolean isPaused = true;
    // one step requested while paused ("Step" button)
    private volatile boolean singleStep = false;
    private volatile int simDelay = 100; // delay in ms between steps

    // reporting metrics
    private volatile long currentStep = 0;
    private volatile long simulationStartWallTimeMs = 0;
    private long lastGuiUpdate = 0;

    public SimulationRunner(TraciConnectionFactory connectionFactory, Object traciLock) {
        this.connectionFactory = connectionFactory;
        this.traciLock = traciLock;
    }

    /**
     * Starts SUMO and opens the TraCI connection.
     */
    public TraciConnection connect(String sumo, String config) throws Exception {
        conn = connectionFactory.open(sumo, config);
        isRunning = true;

        // Reset timers for the new session
        simulationStartWallTimeMs = System.currentTimeMillis();
        currentStep = 0;
        return conn;
    }

    /**
     * Starts the simulation loop in a background thread.
     * @param handler work done after each time step (data refresh, statistics, traffic light logic)
     * @param guiRefresh called at most every 33 ms after a step, outside the lock
     */
    public void startLoop(StepHandler handler, Runnable guiRefresh) {
        simThread = new Thread(() -> runLoop(handler, guiRefresh), "Sim-Thread");
        simThread.start();
    }

    /**
     * The main simulation loop. Advances SUMO step-by-step while not paused and throttles the GUI refresh.
     */
    private void runLoop(StepHandler handler, Runnable guiRefresh) {
        while (isRunning) {
            try {
                if (!isPaused || singleStep) {
                    singleStep = false;
                    step(handler);

                    // Notify GUI (Thread-Safe)
                    long now = System.currentTimeMillis();
                    if (now - lastGuiUpdate > 33) {
                        guiRefresh.run();
                        lastGuiUpdate = now;
                    }
                }

                // Control Simulation Speed
                Thread.sleep(simDelay);

            } catch (Exception e) {
                log.log(Level.SEVERE, "Error in simulation loop: " + e.getMessage(), e);
                // Emergency Stop to prevent log spamming
                stop();
            }
        }
    }

    /**
     * Executes exactly one simulation step under the TraCI lock.
     */
    public void step(StepHandler handler) throws Exception {
        // Critical Section: Exclusive access to TraCI
        synchronized (traciLock) {
            if (!isRunning) return; // stopped while waiting for the lock
            conn.do_timestep();
            currentStep++;
            handler.afterStep(conn, currentStep);
        }
    }

    public void stop() {
        isRunning = false;
        try {
            if (conn != null && !conn.isClosed()) {
                conn.close();
            }
        } catch (Exception e) {
            log.log(Level.SEVERE, "Error closing connection.", e);
        }
    }

    /**
     * Stops the simulation, waits for the loop thread to end and forgets the connection,
     * so {@link #connect} can start a new one (e.g. with another map).
     */
    public void shutdown() throws InterruptedException {
        synchronized (traciLock) {
            stop();
        }
        Thread thread = simThread;
        if (thread != null && thread != Thread.currentThread()) thread.join(5000);
        simThread = null;
        conn = null;
        isPaused = true;
        currentStep = 0;
    }

    public void pause() { isPaused = true; }
    public void resume() { isPaused = false; }

    /** Advances exactly one step if the simulation is paused. */
    public void stepOnce() {
        if (isPaused) singleStep = true;
    }

    public void setSpeedMultiplier(int value) {
        if (value > 0) this.simDelay = 500 / value;
    }

    public TraciConnection getConnection() { return conn; }
    public boolean isRunning() { return isRunning; }
    public boolean isPaused() { return isPaused; }
    public long getCurrentStep() { return currentStep; }
    public long getSimulationStartWallTimeMs() { return simulationStartWallTimeMs; }
    int getSimDelay() { return simDelay; }
}
