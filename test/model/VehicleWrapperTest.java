package model;

import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.objects.SumoColor;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import traci.FakeTraciConnection;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VehicleWrapperTest {

    private Color colorFromSumo(int r, int g, int b) {
        FakeTraciConnection fake = new FakeTraciConnection()
                .answer(Vehicle.getColor("v"), new SumoColor(r, g, b, 255))
                .answer(Vehicle.getLength("v"), 5.0)
                .answer(Vehicle.getWidth("v"), 1.8)
                .answer(Vehicle.getTypeID("v"), "car");
        return new VehicleWrapper("v", fake).getColor();
    }

    @Test
    void readsBrightColorsFromSumo() {
        // SUMO's default vehicle color is yellow (255, 255, 0)
        assertEquals(Color.rgb(255, 255, 0), colorFromSumo(255, 255, 0));
        assertEquals(Color.rgb(200, 128, 10), colorFromSumo(200, 128, 10));
    }

    @Test
    void readsDarkColorsFromSumo() {
        assertEquals(Color.rgb(0, 100, 127), colorFromSumo(0, 100, 127));
    }
}
