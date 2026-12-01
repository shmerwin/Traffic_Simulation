package view;

import controller.SimulationController;
import controller.SimulationException;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.util.StringConverter;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.geometry.Orientation;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.io.File;
import java.io.IOException;

/**
 * Represents the control bar containing the buttons to control the simulation (play, pause, speed)
 * Extends HBox which arranges the control elements in a horizontal row.
 */
public class FxControlPanel extends HBox {

    private Button playButton;
    private Button pauseButton;
    private Button exportCsvButton;
    private Button exportPdfButton;
    private Slider speedSlider;
    private SimulationController controller;

    private Button fitButton;
    private Runnable onFitMap = () -> {};
    private Runnable onScenarioChanged = () -> {};
    private java.util.function.Consumer<Boolean> onCongestionToggle = on -> {};

    public FxControlPanel(SimulationController controller) {
        this.controller = controller;

        getStyleClass().add("toolbar");
        setAlignment(Pos.CENTER_LEFT);

        // title
        Label title = new Label("Traffic Simulation");
        title.getStyleClass().add("app-title");
        Label subtitle = new Label("SUMO · TraCI");
        subtitle.getStyleClass().add("app-subtitle");
        VBox titleBox = new VBox(0, title, subtitle);
        titleBox.setPadding(new Insets(0, 12, 0, 0));

        playButton = new Button("▶  Play");
        playButton.getStyleClass().add("primary");
        pauseButton = new Button("⏸  Pause");
        exportCsvButton = new Button("Export CSV");
        exportPdfButton = new Button("Export PDF");
        fitButton = new Button("Fit map");

        // slider from 1 to 10 for speed multiplier
        speedSlider = new Slider(1, 10, 1);
        speedSlider.setShowTickMarks(true);
        speedSlider.setMajorTickUnit(1);
        speedSlider.setMinorTickCount(0);
        speedSlider.setSnapToTicks(true);
        speedSlider.setBlockIncrement(1);
        speedSlider.setPrefWidth(150);
        Label speedLabel = new Label("Speed");
        speedLabel.getStyleClass().add("toolbar-label");
        Label speedValue = new Label("1×");
        speedValue.getStyleClass().add("speed-value");

        /**
         * Actions which are executed when the buttons are clicked via lambda expressions
         * Parameter 'e' holds the details of the click event (ActionEvent).
         */
        playButton.setOnAction(e -> {
            try {
                controller.play();
            } catch (SimulationException ex) {
                showAlert(Alert.AlertType.ERROR, "SUMO could not be started",
                        ex.getMessage() + "\nIs SUMO installed and on the PATH?");
            }
        });
        pauseButton.setOnAction(e -> controller.pause());
        Button stepButton = new Button("\u23ED  Step");
        stepButton.setOnAction(e -> {
            controller.pause();
            controller.stepOnce();
        });
        fitButton.setOnAction(e -> onFitMap.run());

        exportCsvButton.setOnAction(e -> exportCsv());
        exportPdfButton.setOnAction(e -> exportPdf());

        /**
         * Listener to observe changes to the slider's value
         * Using the new value to update the simulation speed immediately.
         * Removed 'isValueChanging' check to ensure updates are always sent.
         */
        speedSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            speedValue.setText(newVal.intValue() + "×");
            if (controller != null) {
                controller.setSpeedMultiplier(newVal.intValue());
            }
        });

        // map selection; switching stops the current simulation, the new map starts with Play
        ComboBox<String> scenario = new ComboBox<>();
        scenario.getItems().addAll(SimulationController.SCENARIOS.keySet());
        SimulationController.SCENARIOS.forEach((name, file) -> {
            if (file.equals(controller.getConfigFile())) scenario.setValue(name);
        });
        scenario.setOnAction(e -> {
            String file = SimulationController.SCENARIOS.get(scenario.getValue());
            if (file == null || file.equals(controller.getConfigFile())) return;
            try {
                controller.loadScenario(file);
                onScenarioChanged.run();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });

        // traffic light control, can be changed while the simulation runs
        Label signalLabel = new Label("Signals");
        signalLabel.getStyleClass().add("toolbar-label");
        ComboBox<String> signalMode = new ComboBox<>();
        signalMode.getItems().addAll(SimulationController.SIGNAL_MODES);
        signalMode.setValue(controller.getSignalMode());
        signalMode.setConverter(new StringConverter<>() {
            @Override public String toString(String mode) { return signalModeName(mode); }
            @Override public String fromString(String text) { return text; }
        });
        signalMode.setOnAction(e -> controller.setSignalMode(signalMode.getValue()));

        ToggleButton congestion = new ToggleButton("Congestion");
        congestion.selectedProperty().addListener((obs, old, on) -> onCongestionToggle.accept(on));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Add all control components (children) to our HBox so they are displayed
        getChildren().addAll(titleBox, separator(), scenario, playButton, pauseButton, stepButton, separator(),
                speedLabel, speedSlider, speedValue, separator(), signalLabel, signalMode, separator(), fitButton, congestion,
                spacer, exportCsvButton, exportPdfButton);
    }

    /** Name of a signal mode as shown in the GUI. */
    public static String signalModeName(String mode) {
        return switch (mode) {
            case "adaptive" -> "Adaptive";
            case "fixed" -> "Fixed time";
            case "actuated" -> "Actuated";
            case "rl" -> "Q-learning (RL)";
            default -> mode;
        };
    }

    /** Action of the "Congestion" toggle. */
    public void setOnCongestionToggle(java.util.function.Consumer<Boolean> onCongestionToggle) {
        this.onCongestionToggle = onCongestionToggle;
    }

    /** Called after another map was chosen. */
    public void setOnScenarioChanged(Runnable onScenarioChanged) {
        this.onScenarioChanged = onScenarioChanged;
    }

    /** Action of the "Fit map" button. */
    public void setOnFitMap(Runnable onFitMap) {
        this.onFitMap = onFitMap;
    }

    private static Separator separator() {
        Separator separator = new Separator(Orientation.VERTICAL);
        separator.setPadding(new Insets(0, 4, 0, 4));
        return separator;
    }

    private void exportCsv() {
        if (controller == null) {
            showAlert(Alert.AlertType.WARNING, "Export not available", "Controller not connected.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export CSV Report");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files (*.csv)", "*.csv"));
        chooser.setInitialFileName("simulation_report.csv");

        File file = chooser.showSaveDialog(getWindowSafe());
        if (file == null) return;

        exportCsvButton.setDisable(true);

        new Thread(() -> {
            try {
                controller.exportCsvReport(file);
                Platform.runLater(() -> showAlert(Alert.AlertType.INFORMATION,
                        "Export successful",
                        "CSV report saved to:\n" + file.getAbsolutePath()));
            } catch (IOException ex) {
                Platform.runLater(() -> showAlert(Alert.AlertType.ERROR,
                        "Export failed",
                        "Could not write report:\n" + ex.getMessage()));
            } finally {
                Platform.runLater(() -> exportCsvButton.setDisable(false));
            }
        }, "csv-export").start();
    }

    private void exportPdf() {
        if (controller == null) {
            showAlert(Alert.AlertType.WARNING, "Export not available", "Controller not connected.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export PDF Report");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF files (*.pdf)", "*.pdf"));
        chooser.setInitialFileName("simulation_report.pdf");

        File file = chooser.showSaveDialog(getWindowSafe());
        if (file == null) return;

        exportPdfButton.setDisable(true);

        new Thread(() -> {
            try {
                controller.exportPdfReport(file);
                Platform.runLater(() -> showAlert(Alert.AlertType.INFORMATION,
                        "Export successful",
                        "PDF report saved to:\n" + file.getAbsolutePath()));
            } catch (Exception ex) {
                Platform.runLater(() -> showAlert(Alert.AlertType.ERROR,
                        "Export failed",
                        "Could not write report:\n" + ex.getMessage()));
            } finally {
                Platform.runLater(() -> exportPdfButton.setDisable(false));
            }
        }, "pdf-export").start();
    }

    private Window getWindowSafe() {
        return (getScene() != null) ? getScene().getWindow() : null;
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = Theme.alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        Window owner = getWindowSafe();
        if (owner != null) alert.initOwner(owner);
        alert.show();
    }
}
