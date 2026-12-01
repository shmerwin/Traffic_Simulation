package view;

import javafx.scene.Scene;
import javafx.scene.control.Alert;

/**
 * Central place for the application's look: the stylesheet and styled dialogs.
 */
public final class Theme {

    private static final String STYLESHEET = "/styles/app.css";

    private Theme() {
    }

    public static void apply(Scene scene) {
        var url = Theme.class.getResource(STYLESHEET);
        if (url != null) scene.getStylesheets().add(url.toExternalForm());
    }

    /** Creates an alert that uses the same stylesheet as the main window. */
    public static Alert alert(Alert.AlertType type) {
        Alert alert = new Alert(type);
        var url = Theme.class.getResource(STYLESHEET);
        if (url != null) alert.getDialogPane().getStylesheets().add(url.toExternalForm());
        return alert;
    }
}
