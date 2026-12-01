package view;

import controller.SimulationController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Manages the main application window layout
 * Assembles the map canvas, control panels and info tabs
 */
public class FxMainFrame {

    private FxMapCanvas mapCanvas;
    private FxControlPanel controlPanel;

    // the sub-panels for the tabs
    private FxVehiclePanel vehiclePanel;
    private FxTrafficLightPanel trafficLightPanel;
    private FxStatisticsPanel statisticsPanel;
    private TabPane infoTabs;
    private FxStatusBar statusBar;
    private FxVehicleCard vehicleCard;
    private SimulationController controller;
    private long lastRouteUpdate;

    /**
     * Configures the primary stage and initializes all sub-panels.
     * @param stage The primary stage (window) passed from Main.java
     * @param controller The simulation controller reference
     */
    public FxMainFrame(Stage stage, SimulationController controller) {
        this.controller = controller;
        stage.setTitle("Traffic Simulation");
        BorderPane root = new BorderPane();

        // MapCanvas (Center)
        mapCanvas = new FxMapCanvas(controller);
        // Canvas wrapped in a StackPane to automatically resize and fill the available space in the center
        StackPane mapHolder = new StackPane(mapCanvas);
        mapHolder.setStyle("-fx-background-color: #1b1f24;");
        // for the canvas to resize dynamically to match the window size
        mapCanvas.widthProperty().bind(mapHolder.widthProperty());
        mapCanvas.heightProperty().bind(mapHolder.heightProperty());
        root.setCenter(mapHolder);

        // details of a clicked vehicle, floating in the upper right corner of the map
        vehicleCard = new FxVehicleCard(mapCanvas::setFollowVehicle, () -> {
            vehicleCard.hide();
            mapCanvas.clearVehicleSelection();
        });
        StackPane.setAlignment(vehicleCard, Pos.TOP_RIGHT);
        StackPane.setMargin(vehicleCard, new Insets(12));
        mapHolder.getChildren().add(vehicleCard);
        mapCanvas.setOnVehicleClicked(car -> {
            vehicleCard.show(car);
            vehicleCard.update(controller);
            mapCanvas.selectVehicle(car.getId(), controller.getRemainingRoute(car.getId()));
        });
        stage.setMaximized(true);

        // ControlPanel (Top)
        controlPanel = new FxControlPanel(controller);
        controlPanel.setOnFitMap(mapCanvas::fitToMap);
        controlPanel.setOnCongestionToggle(mapCanvas::setShowCongestion);
        controlPanel.setOnScenarioChanged(() -> {
            vehicleCard.hide();
            mapCanvas.clearVehicleSelection();
            mapCanvas.focusOn(null);
            mapCanvas.fitToMap();
            refresh();
        });
        root.setTop(controlPanel);

        // Status bar (Bottom)
        statusBar = new FxStatusBar(controller, controller.getConfigFile());
        root.setBottom(statusBar);

        // Info Tabs (Right)
        infoTabs = new TabPane();
        infoTabs.getStyleClass().add("side-tabs");
        infoTabs.setPrefWidth(340);
        infoTabs.setMinWidth(340);
        infoTabs.setMaxWidth(340);

        // Create and add Vehicle Tab
        vehiclePanel = new FxVehiclePanel(controller);
        Tab vehicleTab = new Tab("Vehicle", vehiclePanel);
        vehicleTab.setClosable(false);

        // Create and add Traffic Light Tab
        trafficLightPanel = new FxTrafficLightPanel(controller);
        Tab lightsTab = new Tab("Traffic Lights", trafficLightPanel);
        lightsTab.setClosable(false);

        // Create and add Statistics Tab
        statisticsPanel = new FxStatisticsPanel(controller);
        ScrollPane statsScroll = new ScrollPane(statisticsPanel);
        statsScroll.setFitToWidth(true);
        statsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Tab statsTab = new Tab("Statistics", statsScroll);
        statsTab.setClosable(false);

        infoTabs.getTabs().addAll(vehicleTab, lightsTab, statsTab);

        // selecting a traffic light on the map or in the list keeps both in sync
        mapCanvas.setOnTrafficLightClicked(tls -> {
            infoTabs.getSelectionModel().select(lightsTab);
            trafficLightPanel.select(tls.getId());
        });
        trafficLightPanel.setOnSelect(mapCanvas::focusOn);
        root.setRight(infoTabs);

        // Connect View to Controller
        controller.setView(this);

        // Create the scene containing the layout (root) with a default size and display the window
        Scene scene = new Scene(root, 1200, 800);
        Theme.apply(scene);
        stage.setScene(scene);
        stage.show();

        mapCanvas.draw();
    }
    /**
     * Updates all UI components. Called by the controller loop.
     */
    public void refresh() {
        if (mapCanvas != null){
            mapCanvas.draw();
        }
        if (trafficLightPanel != null){
            trafficLightPanel.update();
        }
        if (statisticsPanel != null){
            statisticsPanel.update();
        }
        if (statusBar != null) {
            statusBar.update();
        }
        if (vehicleCard != null && vehicleCard.getVehicleId() != null) {
            vehicleCard.update(controller);
            // vehicles can be rerouted, so the drawn route is refreshed every two seconds
            long now = System.currentTimeMillis();
            if (now - lastRouteUpdate > 2000) {
                lastRouteUpdate = now;
                mapCanvas.updateRoute(controller.getRemainingRoute(vehicleCard.getVehicleId()));
            }
        }
        // vehicle panel does not need constant updates unless opened
    }
}