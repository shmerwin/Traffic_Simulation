package view;

import controller.SimulationController;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import model.VehicleWrapper;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Floating card on the map with the details of the selected vehicle (replaces the old info dialog).
 * "Follow" keeps the camera on the vehicle.
 */
public class FxVehicleCard extends VBox {

    private final Label title = new Label();
    private final Rectangle colorSwatch = new Rectangle(12, 12);
    private final Label type = new Label();
    private final Label speed = new Label();
    private final Label road = new Label();
    private final ToggleButton follow = new ToggleButton("Follow");
    private String vehicleId;

    public FxVehicleCard(Consumer<Boolean> onFollow, Runnable onClose) {
        getStyleClass().add("map-card");
        setSpacing(4);
        setPadding(new Insets(10, 12, 10, 12));
        setMaxWidth(260);
        setMaxHeight(Region.USE_PREF_SIZE);

        title.getStyleClass().add("card-title");
        colorSwatch.setArcWidth(4);
        colorSwatch.setArcHeight(4);
        Button close = new Button("✕");
        close.getStyleClass().add("card-close");
        close.setOnAction(e -> onClose.run());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, colorSwatch, title, spacer, close);
        header.setAlignment(Pos.CENTER_LEFT);

        for (Label l : new Label[]{type, speed, road}) {
            l.getStyleClass().add("card-line");
            l.setWrapText(true);
        }
        follow.setMaxWidth(Double.MAX_VALUE);
        follow.selectedProperty().addListener((obs, old, on) -> onFollow.accept(on));

        getChildren().addAll(header, type, speed, road, follow);
        setVisible(false);
        setManaged(false);
    }

    public void show(VehicleWrapper car) {
        vehicleId = car.getId();
        follow.setSelected(false);
        setVisible(true);
        setManaged(true);
    }

    public void hide() {
        vehicleId = null;
        follow.setSelected(false);
        setVisible(false);
        setManaged(false);
    }

    public String getVehicleId() {
        return vehicleId;
    }

    /**
     * Refreshes the values; if the vehicle has left the simulation, the card says so and following stops.
     */
    public void update(SimulationController controller) {
        if (vehicleId == null) return;
        VehicleWrapper car = controller.getActiveVehicles().get(vehicleId);
        title.setText(vehicleId);
        if (car == null) {
            type.setText("Arrived at its destination");
            speed.setText("");
            road.setText("");
            follow.setSelected(false);
            follow.setDisable(true);
            return;
        }
        follow.setDisable(false);
        Color color = car.getColor() == null ? Color.GRAY : car.getColor();
        colorSwatch.setFill(color);
        type.setText("Type " + car.getType());
        speed.setText(String.format(Locale.US, "Speed %.1f km/h", car.getSpeed() * 3.6));
        String street = controller.getStreetName(car.getRoadId());
        road.setText(street.isEmpty() ? "Road " + car.getRoadId() : street + "  (" + car.getRoadId() + ")");
    }
}
