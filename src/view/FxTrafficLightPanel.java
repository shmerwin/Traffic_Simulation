package view;

import controller.SimulationController;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import model.TrafficLightWrapper;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * panel to inspect and control traffic lights manually
 * allows switching phases for specific junctions
 * <p>
 * Traffic lights are listed by the names of their streets and can be searched by street name or id.
 * Selecting one here shows it on the map; clicking a stop line on the map selects it here.
 */
public class FxTrafficLightPanel extends VBox {

    private SimulationController controller;
    private final ObservableList<TrafficLightWrapper> lights = FXCollections.observableArrayList();
    private final FilteredList<TrafficLightWrapper> filtered = new FilteredList<>(lights);
    private final TextField searchField = new TextField();
    private final ListView<TrafficLightWrapper> list = new ListView<>(filtered);
    private final TitledPane listPane = new TitledPane();
    private Label nameLabel;
    private Label idLabel;
    private FlowPane signalBox;
    private Label phaseLabel;
    private Label waitingLabel;
    private Button nextPhaseButton;
    private TextField phaseDurationField;
    private Button setDurationButton;
    private Consumer<TrafficLightWrapper> onSelect = tls -> {};
    // the light whose signals are currently shown, to avoid rebuilding the signal chips every refresh
    private String shownState = "";

    public FxTrafficLightPanel(SimulationController controller) {
        this.controller = controller;
        setSpacing(10);
        setPadding(new Insets(10));

        // search and list
        searchField.setPromptText("Search street or ID");
        searchField.textProperty().addListener((obs, old, text) -> applyFilter(text));
        list.setPlaceholder(new Label("Press Play to load the traffic lights"));
        list.setPrefHeight(260);
        // the list must not grow with long ids (e.g. joined junctions), entries are shortened instead
        list.setMinWidth(0);
        list.setPrefWidth(0);
        list.setCellFactory(view -> new LightCell());
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, tls) -> {
            shownState = "";
            updateInfo();
            if (tls != null) onSelect.accept(tls);
        });
        VBox listBox = new VBox(6, searchField, list);
        VBox.setVgrow(list, Priority.ALWAYS);
        listPane.setText("Traffic Lights");
        listPane.setContent(listBox);
        listPane.setCollapsible(false);

        // status of the selected light
        nameLabel = new Label("No traffic light selected");
        nameLabel.getStyleClass().add("tls-name");
        nameLabel.setWrapText(true);
        idLabel = new Label("Click a stop line on the map or pick one from the list.");
        idLabel.getStyleClass().add("hint");
        idLabel.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        idLabel.setMinWidth(0);
        // traffic lights with many signals wrap into several rows
        signalBox = new FlowPane(3, 3);
        phaseLabel = new Label();
        waitingLabel = new Label();
        VBox statusBox = new VBox(6, nameLabel, idLabel, signalBox, phaseLabel, waitingLabel);
        TitledPane statusPane = new TitledPane("Status", statusBox);
        statusPane.setCollapsible(false);

        // manual control
        nextPhaseButton = new Button("Next Phase");
        nextPhaseButton.setMaxWidth(Double.MAX_VALUE);
        nextPhaseButton.setOnAction(e -> switchPhase());

        phaseDurationField = new TextField("10");
        phaseDurationField.setPromptText("seconds");
        setDurationButton = new Button("Set Phase Duration (s)");
        setDurationButton.setMaxWidth(Double.MAX_VALUE);
        setDurationButton.setOnAction(e -> setPhaseDuration());

        VBox controlBox = new VBox(6, nextPhaseButton, phaseDurationField, setDurationButton);
        TitledPane controlPane = new TitledPane("Control", controlBox);
        controlPane.setCollapsible(false);

        getChildren().addAll(listPane, statusPane, controlPane);
        VBox.setVgrow(listPane, Priority.ALWAYS);
        updateInfo();
    }

    /** Called when the user selects a traffic light in the list. */
    public void setOnSelect(Consumer<TrafficLightWrapper> onSelect) {
        this.onSelect = onSelect;
    }

    /** Selects the traffic light with this id (e.g. after a click on the map) and clears a search that hides it. */
    public void select(String id) {
        TrafficLightWrapper tls = controller.getTrafficLights().get(id);
        if (tls == null) return;
        if (!filtered.contains(tls)) searchField.clear();
        list.getSelectionModel().select(tls);
        list.scrollTo(tls);
    }

    public TrafficLightWrapper getSelected() {
        return list.getSelectionModel().getSelectedItem();
    }

    /**
     * updates the panel content
     * refreshes the list when traffic lights were loaded and the status of the selected one
     */
    public void update() {
        if (controller == null) {
            return;
        }

        Map<String, TrafficLightWrapper> all = controller.getTrafficLights();
        if (all.size() != lights.size()) {
            TrafficLightWrapper selected = getSelected();
            lights.setAll(all.values());
            lights.sort(Comparator.comparing(TrafficLightWrapper::getDisplayName, String.CASE_INSENSITIVE_ORDER));
            listPane.setText("Traffic Lights (" + lights.size() + ")");
            if (selected != null) list.getSelectionModel().select(selected);
        }
        updateInfo();
    }

    private void applyFilter(String text) {
        String query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        filtered.setPredicate(tls -> query.isEmpty()
                || tls.getDisplayName().toLowerCase(Locale.ROOT).contains(query)
                || tls.getId().toLowerCase(Locale.ROOT).contains(query));
    }

    private void updateInfo() {
        TrafficLightWrapper tls = getSelected();

        // case: nothing selected
        if (tls == null) {
            nameLabel.setText("No traffic light selected");
            idLabel.setText("Click a stop line on the map or pick one from the list.");
            signalBox.getChildren().clear();
            phaseLabel.setText("");
            waitingLabel.setText("");
            nextPhaseButton.setDisable(true);
            setDurationButton.setDisable(true);
            shownState = "";
            return;
        }

        // case: something selected
        nameLabel.setText(tls.getDisplayName());
        idLabel.setText("ID " + tls.getId());
        if (!tls.getCurrentState().equals(shownState)) {
            shownState = tls.getCurrentState();
            signalBox.getChildren().clear();
            for (char c : shownState.toCharArray()) {
                Region chip = new Region();
                chip.getStyleClass().addAll("signal-chip", signalClass(c));
                signalBox.getChildren().add(chip);
            }
        }
        phaseLabel.setText(tls.getNumPhases() > 0
                ? "Phase " + (tls.getCurrentPhase() + 1) + " of " + tls.getNumPhases()
                : "Phase " + tls.getCurrentPhase() + " (program could not be read, cannot be switched)");
        waitingLabel.setText("Waiting vehicles: " + tls.getWaitingVehicleCount());
        nextPhaseButton.setDisable(tls.getNumPhases() <= 0);
        setDurationButton.setDisable(false);
    }

    private static String signalClass(char state) {
        return switch (state) {
            case 'r', 'R' -> "signal-red";
            case 'y', 'Y', 'u', 'U' -> "signal-yellow";
            case 'g', 'G' -> "signal-green";
            default -> "signal-off";
        };
    }

    /**
     * helper to switch the traffic light phase
     */
    private void switchPhase() {
        TrafficLightWrapper tls = getSelected();
        if (controller == null || tls == null) {
            return;
        }
        controller.nextTrafficLightPhase(tls.getId());
        shownState = "";
        updateInfo();
    }

    /**
     * Read the duration from the text field and apply it to the currently selected traffic light
     */
    private void setPhaseDuration() {
        TrafficLightWrapper tls = getSelected();
        if (controller == null || tls == null) return;

        try {
            double seconds = Double.parseDouble(phaseDurationField.getText().trim());
            if (seconds <= 0) throw new NumberFormatException();

            // Recommended: call through controller (thread-safe)
            controller.setTrafficLightPhaseDuration(tls.getId(), seconds);
            updateInfo();

        } catch (NumberFormatException ex) {
            Alert a = Theme.alert(Alert.AlertType.WARNING);
            a.setHeaderText("Invalid duration");
            a.setContentText("Please enter a positive number (seconds).");
            a.showAndWait();
        }
    }

    /** List entry: street names, and the SUMO id below in small print. */
    private static class LightCell extends ListCell<TrafficLightWrapper> {
        private final Label name = new Label();
        private final Label id = new Label();
        private final VBox box = new VBox(1, name, id);

        LightCell() {
            id.getStyleClass().add("list-secondary");
            name.setTextOverrun(OverrunStyle.ELLIPSIS);
            id.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
            name.setMinWidth(0);
            id.setMinWidth(0);
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(TrafficLightWrapper tls, boolean empty) {
            super.updateItem(tls, empty);
            if (empty || tls == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            name.setText(tls.getDisplayName());
            id.setText(tls.getId());
            id.setVisible(!tls.getId().equals(tls.getDisplayName()));
            id.setManaged(id.isVisible());
            setText(null);
            setGraphic(box);
        }
    }
}
