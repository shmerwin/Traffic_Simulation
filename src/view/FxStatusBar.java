package view;

import controller.SimulationController;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.Locale;

/**
 * Status line at the bottom of the window: simulation state, step, vehicle count and average speed.
 */
public class FxStatusBar extends HBox {

    private final SimulationController controller;
    private final Label state = new Label();
    private final Label step = new Label();
    private final Label vehicles = new Label();
    private final Label speed = new Label();
    private final Label signals = new Label();
    private final Label scenario = new Label();

    public FxStatusBar(SimulationController controller, String scenarioName) {
        this.controller = controller;
        getStyleClass().add("status-bar");
        setAlignment(Pos.CENTER_LEFT);

        for (Label label : new Label[]{state, step, vehicles, speed, signals, scenario}) {
            label.getStyleClass().add("status-label");
        }
        scenario.setText(scenarioName);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        getChildren().addAll(state, step, vehicles, speed, signals, spacer, scenario);
        update();
    }

    public void update() {
        state.getStyleClass().removeAll("status-running", "status-paused", "status-idle");
        if (!controller.isConnected()) {
            state.setText("\u25CF  Not started");
            state.getStyleClass().add("status-idle");
        } else if (controller.isPaused()) {
            state.setText("\u25CF  Paused");
            state.getStyleClass().add("status-paused");
        } else {
            state.setText("\u25CF  Running");
            state.getStyleClass().add("status-running");
        }
        step.setText("Step " + controller.getCurrentStep());
        scenario.setText(controller.getConfigFile());
        vehicles.setText("Vehicles " + controller.getActiveVehicles().size());
        speed.setText(String.format(Locale.US, "Avg speed %.1f km/h", controller.getCurrentAvgSpeed()));
        signals.setText("Signals " + FxControlPanel.signalModeName(controller.getSignalMode()));
    }
}
