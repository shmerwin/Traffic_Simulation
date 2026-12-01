package view;

import controller.SimulationController;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.geometry.VPos;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.WritableImage;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Affine;
import javafx.scene.transform.Transform;
import javafx.util.Duration;
import model.EdgeWrapper;
import model.MapGeometry;
import model.MapShape;
import model.TrafficLightWrapper;
import model.VehicleWrapper;
import de.tudresden.sumo.objects.SumoPosition2D;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The main drawing canvas responsible for rendering the simulation map.
 * <p>
 * The map is drawn in layers, bottom to top: background, polygons from the scenario (parks, water,
 * buildings), road edges, junction areas, lanes, lane markings, stop lines of the traffic lights,
 * vehicles and finally the overlay with the counters and a scale bar.
 * Each layer is finished before the next starts, so lanes never cover each other's borders.
 * <p>
 * Layers 1-5 do not change while the simulation runs. They are rendered into an image once
 * (see {@link #drawStaticLayer}) and every frame only draws that image plus stop lines, vehicles and overlay.
 */
public class FxMapCanvas extends Canvas {

    private SimulationController controller;

    // colors (dark map style)
    private static final Color COLOR_BACKGROUND = Color.web("#1b1f24");
    private static final Color COLOR_AREA = Color.web("#232830");
    private static final Color COLOR_GREEN = Color.web("#1f3326");
    private static final Color COLOR_WATER = Color.web("#1b2f47");
    private static final Color COLOR_BUILDING = Color.web("#2e343c");
    private static final Color COLOR_BUILDING_EDGE = Color.web("#3a414b");
    private static final Color COLOR_ROAD = Color.web("#4a515b");
    private static final Color COLOR_ROAD_EDGE = Color.web("#101317");
    private static final Color COLOR_MARKING = Color.web("#c9ced6", 0.55);
    private static final Color COLOR_SIGNAL_RED = Color.web("#ef4444");
    private static final Color COLOR_SIGNAL_YELLOW = Color.web("#facc15");
    private static final Color COLOR_SIGNAL_GREEN = Color.web("#22c55e");
    private static final Color COLOR_SIGNAL_OFF = Color.web("#6b7280");
    private static final Color COLOR_OVERLAY = Color.web("#0f1216", 0.78);
    private static final Color COLOR_TEXT = Color.web("#e5e7eb");
    private static final Color COLOR_TEXT_MUTED = Color.web("#9ca3af");

    // details are only drawn when they are at least this many pixels wide
    private static final double MIN_POLYGON_PIXELS = 2.0;
    private static final double MARKINGS_FROM_SCALE = 3.0;   // pixels per meter
    private static final double OUTLINES_FROM_SCALE = 0.6;
    private static final double MIN_VEHICLE_PIXELS = 6.0;
    private static final double FOCUS_ZOOM = 0.6;            // zoom level used when jumping to a traffic light

    // navigation state
    private double zoom = 1.0;
    private double camX = 0;
    private double camY = 0;
    private boolean firstLoad = true;
    private double lastMouseX, lastMouseY;

    // traffic light selected in the side panel, highlighted on the map
    private TrafficLightWrapper selectedLight;
    private Consumer<TrafficLightWrapper> onTrafficLightClicked = tls -> {};

    // vehicle selected by a click: highlighted, its remaining route drawn, optionally followed by the camera
    private String selectedVehicleId;
    private List<String> selectedRoute = List.of();
    private boolean followVehicle;
    private Consumer<VehicleWrapper> onVehicleClicked = car -> {};
    private Map<String, EdgeWrapper> laneById = Map.of();
    private boolean showCongestion;
    private final ContextMenu roadMenu = new ContextMenu();
    private static final Color COLOR_CLOSED = Color.web("#ef4444");
    private Map<String, List<EdgeWrapper>> lanesByEdge = Map.of();
    private static final Color[] CONGESTION_COLORS = {
            Color.web("#facc15", 0.55), Color.web("#f97316", 0.65), Color.web("#ef4444", 0.75)};
    private static final int[] CONGESTION_LEVELS = {1, 3, 6}; // slow vehicles on an edge
    private static final Color COLOR_SELECTION = Color.web("#3b82f6");

    // cached image of the static map layers and the view it was rendered for
    private static final double LAYER_MARGIN = 0.35;        // extra area on each side, as a share of the view
    private static final double MAX_LAYER_PIXELS = 4096;    // common maximum texture size of the graphics pipeline
    private Canvas layerCanvas;
    private WritableImage staticLayer;
    private double layerCamX, layerCamY, layerZoom, layerViewW, layerViewH, layerMarginX, layerMarginY;
    private int layerContent;
    private final PauseTransition rerenderAfterZoom = new PauseTransition(Duration.millis(150));

    public FxMapCanvas(SimulationController controller) {
        this.controller = controller;

        rerenderAfterZoom.setOnFinished(e -> {
            staticLayer = null;
            draw();
        });

        widthProperty().addListener(evt -> draw());
        heightProperty().addListener(evt -> draw());

        setOnScroll(e -> handleScroll(e));

        setOnMousePressed(e -> {
            lastMouseX = e.getX();
            lastMouseY = e.getY();
        });
        setOnMouseClicked(e -> handleMouseClick(e));
        setOnContextMenuRequested(this::showRoadMenu);

        setOnMouseDragged(e -> {
            double dx = e.getX() - lastMouseX;
            double dy = e.getY() - lastMouseY;
            camX -= dx / getScale();
            camY += dy / getScale();
            lastMouseX = e.getX();
            lastMouseY = e.getY();
            draw();
        });
    }

    /** Shows or hides the congestion heat map. */
    public void setShowCongestion(boolean show) {
        showCongestion = show;
        draw();
    }

    /** Called when the user clicks a vehicle on the map. */
    public void setOnVehicleClicked(Consumer<VehicleWrapper> onVehicleClicked) {
        this.onVehicleClicked = onVehicleClicked;
    }

    /** Highlights a vehicle and draws the given remaining route (edge ids). */
    public void selectVehicle(String vehicleId, List<String> route) {
        selectedVehicleId = vehicleId;
        selectedRoute = route == null ? List.of() : List.copyOf(route);
        draw();
    }

    public void updateRoute(List<String> route) {
        selectedRoute = route == null ? List.of() : List.copyOf(route);
    }

    public void clearVehicleSelection() {
        selectedVehicleId = null;
        selectedRoute = List.of();
        followVehicle = false;
        draw();
    }

    /** While on, every frame centers the selected vehicle. */
    public void setFollowVehicle(boolean follow) {
        followVehicle = follow;
        if (follow && zoom < FOCUS_ZOOM) zoom = FOCUS_ZOOM;
        draw();
    }

    /** Called when the user clicks a stop line on the map. */
    public void setOnTrafficLightClicked(Consumer<TrafficLightWrapper> onTrafficLightClicked) {
        this.onTrafficLightClicked = onTrafficLightClicked;
    }

    /**
     * Highlights the traffic light and moves the view to it, zooming in if the map is shown too small to see it.
     */
    public void focusOn(TrafficLightWrapper tls) {
        selectedLight = tls;
        if (tls == null || tls.getSignalPoints().isEmpty()) {
            draw();
            return;
        }
        firstLoad = false;
        camX = tls.getCenterX();
        camY = tls.getCenterY();
        zoom = Math.max(zoom, FOCUS_ZOOM);
        draw();
    }

    /** Centers the whole map in the view again (used by the "Fit map" button). */
    public void fitToMap() {
        firstLoad = true;
        staticLayer = null;
        draw();
    }

    private void handleMouseClick(MouseEvent e) {
        if (controller == null || !e.isStillSincePress()) return;
        double w = getWidth();
        double h = getHeight();
        double s = getScale();
        double clickSimX = (e.getX() - w / 2.0) / s + camX;
        double clickSimY = camY - (e.getY() - h / 2.0) / s;
        // at small zoom levels vehicles are drawn larger than they are, so accept clicks on the drawn size
        double minRadius = Math.max(2.0, MIN_VEHICLE_PIXELS / s);

        Map<String, VehicleWrapper> vehicles = controller.getActiveVehicles();
        if (vehicles != null) {
            for (VehicleWrapper car : vehicles.values()) {
                double dist = Math.hypot(car.getX() - clickSimX, car.getY() - clickSimY);
                if (dist < Math.max(minRadius, car.getLength() / 2.0)) {
                    onVehicleClicked.accept(car);
                    return;
                }
            }
        }
        Map<String, TrafficLightWrapper> lights = controller.getTrafficLights();
        if (lights != null) {
            for (TrafficLightWrapper tls : lights.values()) {
                for (TrafficLightWrapper.SignalPoint pt : tls.getSignalPoints()) {
                    if (Math.hypot(pt.x - clickSimX, pt.y - clickSimY) < Math.max(4.0, minRadius)) {
                        selectedLight = tls;
                        onTrafficLightClicked.accept(tls);
                        draw();
                        return;
                    }
                }
            }
        }
    }

    /**
     * Right click on a road: offers to close it (accident) or to open it again.
     */
    private void showRoadMenu(ContextMenuEvent e) {
        roadMenu.hide();
        if (controller == null || controller.getMapWidth() == 0) return;
        double s = getScale();
        double x = (e.getX() - getWidth() / 2.0) / s + camX;
        double y = camY - (e.getY() - getHeight() / 2.0) / s;
        EdgeWrapper lane = nearestLane(x, y, Math.max(4.0, 8.0 / s));
        if (lane == null) return;
        String edge = lane.getId().substring(0, lane.getId().lastIndexOf('_'));
        String street = controller.getStreetName(edge);
        String label = street.isEmpty() ? edge : street + "  (" + edge + ")";

        MenuItem item;
        if (controller.isRoadClosed(edge)) {
            item = new MenuItem("Reopen road: " + label);
            item.setOnAction(a -> controller.reopenRoad(edge));
        } else {
            item = new MenuItem("Close road (accident): " + label);
            item.setOnAction(a -> controller.closeRoad(edge));
        }
        roadMenu.getItems().setAll(item);
        roadMenu.show(this, e.getScreenX(), e.getScreenY());
        e.consume();
    }

    /** The lane (not inside a junction) closest to the point, if it is within maxDistance meters. */
    private EdgeWrapper nearestLane(double x, double y, double maxDistance) {
        EdgeWrapper best = null;
        double bestDistance = maxDistance;
        for (EdgeWrapper lane : controller.getMapEdges()) {
            if (lane.getId().startsWith(":") || lane.getId().lastIndexOf('_') <= 0) continue;
            if (!isVisible(lane, x - maxDistance, x + maxDistance, y - maxDistance, y + maxDistance)) continue;
            double d = MapGeometry.distanceToPolyline(x, y, lane.getShapePoints()) - lane.getWidth() / 2.0;
            if (d < bestDistance) {
                bestDistance = d;
                best = lane;
            }
        }
        return best;
    }

    @Override
    public boolean isResizable() { return true; }

    @Override
    public double minWidth(double height) { return 100.0; }

    @Override
    public double minHeight(double width) { return 100.0; }

    @Override
    public double prefWidth(double height) { return 800.0; }

    @Override
    public double prefHeight(double width) { return 600.0; }

    /**
     * Zooms towards the mouse position: the map point under the cursor stays where it is.
     */
    private void handleScroll(ScrollEvent e) {
        double factor = 1.1;
        double w = getWidth();
        double h = getHeight();
        double before = getScale();
        double mouseSimX = (e.getX() - w / 2.0) / before + camX;
        double mouseSimY = camY - (e.getY() - h / 2.0) / before;

        if (e.getDeltaY() < 0) zoom /= factor;
        else zoom *= factor;
        // the cached map is rendered sharp again 150 ms after the last scroll step
        rerenderAfterZoom.playFromStart();

        double after = getScale();
        camX = mouseSimX - (e.getX() - w / 2.0) / after;
        camY = mouseSimY + (e.getY() - h / 2.0) / after;
        draw();
    }

    private double getScale() { return 5.0 * zoom; }

    public void draw() {
        double w = getWidth();
        double h = getHeight();
        GraphicsContext gc = getGraphicsContext2D();

        gc.setFill(COLOR_BACKGROUND);
        gc.fillRect(0, 0, w, h);

        if (controller == null) return;
        double mapWidth = controller.getMapWidth();
        double mapHeight = controller.getMapHeight();

        if (mapWidth == 0 || mapHeight == 0) {
            drawEmptyState(gc, w, h);
            return;
        }

        if (firstLoad) {
            camX = controller.getMapMinX() + (mapWidth / 2.0);
            camY = controller.getMapMinY() + (mapHeight / 2.0);
            double scaleX = w / mapWidth;
            double scaleY = h / mapHeight;
            zoom = (Math.min(scaleX, scaleY)) * 0.9 / 5.0;
            firstLoad = false;
            staticLayer = null;
        }

        VehicleWrapper selectedCar = selectedVehicleId == null ? null : controller.getActiveVehicles().get(selectedVehicleId);
        if (followVehicle && selectedCar != null) {
            camX = selectedCar.getX();
            camY = selectedCar.getY();
        }

        double s = getScale();

        // 1.-5. the parts of the map that do not move come from the cached image
        drawStaticLayer(gc, w, h, s);

        double margin = 50.0;
        double minVisibleX = camX - (w / s) / 2.0 - margin;
        double maxVisibleX = camX + (w / s) / 2.0 + margin;
        double minVisibleY = camY - (h / s) / 2.0 - margin;
        double maxVisibleY = camY + (h / s) / 2.0 + margin;

        gc.save();

        Affine t = new Affine();
        t.appendTranslation(w / 2.0, h / 2.0);
        t.appendScale(s, -s);
        t.appendTranslation(-camX, -camY);
        gc.setTransform(t);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);

        List<EdgeWrapper> edges = controller.getMapEdges();

        // 6. stop lines of the traffic lights, colored by their current signal
        Map<String, TrafficLightWrapper> lights = controller.getTrafficLights();
        if (lights != null) {
            for (TrafficLightWrapper tls : lights.values()) {
                for (TrafficLightWrapper.SignalPoint signal : tls.getSignalPoints()) {
                    if (signal.x >= minVisibleX && signal.x <= maxVisibleX &&
                            signal.y >= minVisibleY && signal.y <= maxVisibleY) {
                        drawSignal(gc, signal, s);
                    }
                }
            }
        }

        // 6. closed roads: red and white stripes like a barrier
        if (!controller.getClosedRoads().isEmpty()) {
            drawClosedRoads(gc, s);
        }

        // 6a. congestion heat map: edges with slow vehicles
        if (showCongestion) {
            drawCongestion(gc, s, minVisibleX, maxVisibleX, minVisibleY, maxVisibleY);
        }

        // 6b. remaining route of the selected vehicle
        if (selectedCar != null && !selectedRoute.isEmpty()) {
            drawRoute(gc, s);
        }

        // 7. vehicles
        Map<String, VehicleWrapper> vehicles = controller.getActiveVehicles();
        int shownCars = 0;

        if (vehicles != null) {
            for (VehicleWrapper car : vehicles.values()) {
                if (car.getX() >= minVisibleX && car.getX() <= maxVisibleX &&
                        car.getY() >= minVisibleY && car.getY() <= maxVisibleY) {

                    if (controller.matchesFilter(car)) {
                        drawVehicle(gc, car, s);
                        shownCars++;
                    }
                }
            }
        }

        if (selectedCar != null) {
            double r = Math.max(selectedCar.getLength(), 12 / s);
            gc.setStroke(COLOR_SELECTION);
            gc.setLineWidth(2.5 / s);
            gc.strokeOval(selectedCar.getX() - r, selectedCar.getY() - r, 2 * r, 2 * r);
        }

        // 8. selected traffic light
        if (selectedLight != null && !selectedLight.getSignalPoints().isEmpty()) {
            drawSelection(gc, selectedLight, s);
        }

        gc.restore();

        // 9. overlay
        drawOverlay(gc, shownCars, edges.size(), lights == null ? 0 : lights.size());
        drawScaleBar(gc, s, h);
        if (showCongestion) drawCongestionLegend(gc, w, h);
    }

    /**
     * Draws the static part of the map (layers 1-5) from the cached image, rendering it first if needed.
     * The image covers the view plus a margin on every side, so moving the map only shifts the image.
     * It is rendered again when the window size or the zoom changes, when the view leaves the margin,
     * or when the map data changed. While zooming, the old image is shown scaled until the zoom settles.
     */
    private void drawStaticLayer(GraphicsContext gc, double w, double h, double s) {
        int content = contentKey();
        if (staticLayer != null && layerContent == content && layerViewW == w && layerViewH == h) {
            double shiftX = (layerCamX - camX) * s;
            double shiftY = (camY - layerCamY) * s;
            boolean inside = Math.abs(shiftX) <= layerMarginX && Math.abs(shiftY) <= layerMarginY;
            if (layerZoom != zoom && rerenderAfterZoom.getStatus() == Animation.Status.RUNNING) {
                // still scrolling: show the old image scaled, the sharp one follows when scrolling stops
                paintLayer(gc, w, h, s);
                return;
            }
            if (layerZoom == zoom && inside) {
                paintLayer(gc, w, h, s);
                return;
            }
        }
        renderStaticLayer(w, h, s, content);
        paintLayer(gc, w, h, s);
    }

    /** Puts the cached image at the place (and size) where its map area currently is on screen. */
    private void paintLayer(GraphicsContext gc, double w, double h, double s) {
        double ratio = s / (5.0 * layerZoom);
        double layerW = layerViewW + 2 * layerMarginX;
        double layerH = layerViewH + 2 * layerMarginY;
        double centerX = w / 2.0 + (layerCamX - camX) * s;
        double centerY = h / 2.0 - (layerCamY - camY) * s;
        gc.drawImage(staticLayer, centerX - layerW * ratio / 2.0, centerY - layerH * ratio / 2.0,
                layerW * ratio, layerH * ratio);
    }

    private void renderStaticLayer(double w, double h, double s, int content) {
        double pixelScale = getScene() != null && getScene().getWindow() != null
                ? getScene().getWindow().getOutputScaleX() : 1.0;
        // margin around the view; limited so the image stays below the usual maximum texture size
        double maxSide = MAX_LAYER_PIXELS / pixelScale;
        layerMarginX = Math.max(0, Math.min(w * LAYER_MARGIN, (maxSide - w) / 2.0));
        layerMarginY = Math.max(0, Math.min(h * LAYER_MARGIN, (maxSide - h) / 2.0));
        double layerW = w + 2 * layerMarginX;
        double layerH = h + 2 * layerMarginY;

        if (layerCanvas == null || layerCanvas.getWidth() != layerW || layerCanvas.getHeight() != layerH) {
            layerCanvas = new Canvas(layerW, layerH);
        }
        GraphicsContext g = layerCanvas.getGraphicsContext2D();
        g.setTransform(new Affine());
        g.setFill(COLOR_BACKGROUND);
        g.fillRect(0, 0, layerW, layerH);

        Affine t = new Affine();
        t.appendTranslation(layerW / 2.0, layerH / 2.0);
        t.appendScale(s, -s);
        t.appendTranslation(-camX, -camY);
        g.setTransform(t);
        drawMapLayers(g, s,
                camX - (layerW / s) / 2.0, camX + (layerW / s) / 2.0,
                camY - (layerH / s) / 2.0, camY + (layerH / s) / 2.0);

        SnapshotParameters params = new SnapshotParameters();
        params.setFill(COLOR_BACKGROUND);
        params.setTransform(Transform.scale(pixelScale, pixelScale));
        int imageW = (int) Math.ceil(layerW * pixelScale);
        int imageH = (int) Math.ceil(layerH * pixelScale);
        WritableImage target = staticLayer != null && staticLayer.getWidth() == imageW && staticLayer.getHeight() == imageH
                ? staticLayer : new WritableImage(imageW, imageH);
        staticLayer = layerCanvas.snapshot(params, target);

        layerCamX = camX;
        layerCamY = camY;
        layerZoom = zoom;
        layerViewW = w;
        layerViewH = h;
        layerContent = content;
    }

    /** Changes when map data is loaded, so the cached image is rendered again. */
    private int contentKey() {
        return 31 * 31 * controller.getMapEdges().size() + 31 * controller.getJunctionShapes().size()
                + controller.getPolygons().size();
    }

    /**
     * Layers 1-5: polygons, road edges, junction areas, lanes and lane markings.
     */
    private void drawMapLayers(GraphicsContext gc, double s,
                               double minVisibleX, double maxVisibleX, double minVisibleY, double maxVisibleY) {
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);

        // 1. polygons of the scenario (parks, water, buildings)
        for (MapShape polygon : controller.getPolygons()) {
            if (polygon.extent() * s >= MIN_POLYGON_PIXELS
                    && polygon.intersects(minVisibleX, maxVisibleX, minVisibleY, maxVisibleY)) {
                drawPolygon(gc, polygon, s);
            }
        }

        // 2.-4. roads: dark edges first, then junction areas, then the lane surfaces on top
        List<EdgeWrapper> edges = controller.getMapEdges();
        if (s >= OUTLINES_FROM_SCALE) {
            gc.setStroke(COLOR_ROAD_EDGE);
            for (EdgeWrapper edge : edges) {
                if (isVisible(edge, minVisibleX, maxVisibleX, minVisibleY, maxVisibleY)) {
                    strokeLane(gc, edge, edge.getWidth() + 0.8, s);
                }
            }
        }
        gc.setFill(COLOR_ROAD);
        for (MapShape junction : controller.getJunctionShapes()) {
            if (junction.intersects(minVisibleX, maxVisibleX, minVisibleY, maxVisibleY)) {
                gc.fillPolygon(junction.xs(), junction.ys(), junction.size());
            }
        }
        gc.setStroke(COLOR_ROAD);
        for (EdgeWrapper edge : edges) {
            if (isVisible(edge, minVisibleX, maxVisibleX, minVisibleY, maxVisibleY)) {
                strokeLane(gc, edge, edge.getWidth(), s);
            }
        }

        // 5. dashed lines between neighbouring lanes of the same road
        if (s >= MARKINGS_FROM_SCALE) {
            gc.setStroke(COLOR_MARKING);
            gc.setLineWidth(0.15);
            gc.setLineCap(StrokeLineCap.BUTT);
            gc.setLineDashes(3.0, 6.0);
            for (EdgeWrapper edge : edges) {
                if (isVisible(edge, minVisibleX, maxVisibleX, minVisibleY, maxVisibleY)) {
                    drawLaneMarking(gc, edge);
                }
            }
            gc.setLineDashes((double[]) null);
            gc.setLineCap(StrokeLineCap.ROUND);
        }
    }

    private void drawEmptyState(GraphicsContext gc, double w, double h) {
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);
        gc.setFill(COLOR_TEXT);
        gc.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 18));
        gc.fillText("No simulation loaded", w / 2.0, h / 2.0 - 14);
        gc.setFill(COLOR_TEXT_MUTED);
        gc.setFont(Font.font("Segoe UI", 13));
        gc.fillText("Press  ▶ Play  to start SUMO and load the map", w / 2.0, h / 2.0 + 14);
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.BASELINE);
    }

    private void drawPolygon(GraphicsContext gc, MapShape polygon, double scale) {
        String type = polygon.type();
        if (!polygon.filled()) {
            gc.setStroke(COLOR_BUILDING_EDGE);
            gc.setLineWidth(1.0 / scale);
            gc.strokePolyline(polygon.xs(), polygon.ys(), polygon.size());
            return;
        }
        if (type.startsWith("building")) {
            gc.setFill(COLOR_BUILDING);
            gc.fillPolygon(polygon.xs(), polygon.ys(), polygon.size());
            if (polygon.extent() * scale > 12) {
                gc.setStroke(COLOR_BUILDING_EDGE);
                gc.setLineWidth(1.0 / scale);
                gc.strokePolygon(polygon.xs(), polygon.ys(), polygon.size());
            }
            return;
        }
        gc.setFill(isGreen(type) ? COLOR_GREEN : isWater(type) ? COLOR_WATER : COLOR_AREA);
        gc.fillPolygon(polygon.xs(), polygon.ys(), polygon.size());
    }

    private static boolean isGreen(String type) {
        return type.startsWith("leisure") || type.contains("park") || type.contains("grass")
                || type.contains("forest") || type.contains("wood") || type.contains("meadow")
                || type.contains("garden") || type.contains("scrub") || type.contains("cemetery")
                || type.contains("farmland") || type.contains("orchard");
    }

    private static boolean isWater(String type) {
        return type.contains("water") || type.contains("river") || type.contains("basin");
    }

    /**
     * Strokes the lane center line with the given width in meters, but at least one pixel.
     */
    private void strokeLane(GraphicsContext gc, EdgeWrapper edge, double width, double scale) {
        List<SumoPosition2D> points = edge.getShapePoints();
        if (points.size() < 2) return;

        gc.setLineWidth(Math.max(width, 1.0 / scale));
        gc.beginPath();
        gc.moveTo(points.get(0).x, points.get(0).y);
        for (int i = 1; i < points.size(); i++) gc.lineTo(points.get(i).x, points.get(i).y);
        gc.stroke();
    }

    /**
     * Draws a dashed line on the right border of every lane that has another lane of the same road to its right.
     * SUMO numbers lanes from the right (index 0), so this is every lane with an index above 0.
     */
    private void drawLaneMarking(GraphicsContext gc, EdgeWrapper edge) {
        String id = edge.getId();
        if (id.startsWith(":")) return; // lanes inside junctions have no markings
        int underscore = id.lastIndexOf('_');
        if (underscore < 0 || id.substring(underscore + 1).equals("0")) return;

        List<SumoPosition2D> points = edge.getShapePoints();
        int n = points.size();
        if (n < 2) return;
        double offset = edge.getWidth() / 2.0;

        gc.beginPath();
        for (int i = 0; i < n; i++) {
            // direction around this point, averaged over the neighbouring segments
            SumoPosition2D a = points.get(Math.max(0, i - 1));
            SumoPosition2D b = points.get(Math.min(n - 1, i + 1));
            double dx = b.x - a.x;
            double dy = b.y - a.y;
            double len = Math.hypot(dx, dy);
            if (len == 0) continue;
            // right-hand normal of the driving direction
            double x = points.get(i).x + dy / len * offset;
            double y = points.get(i).y - dx / len * offset;
            if (i == 0) gc.moveTo(x, y);
            else gc.lineTo(x, y);
        }
        gc.stroke();
    }

    private void drawVehicle(GraphicsContext gc, VehicleWrapper car, double scale) {
        gc.save();
        gc.translate(car.getX(), car.getY());
        gc.rotate(-car.getAngle() + 90);

        double w = car.getWidth();
        double l = car.getLength();

        double currentSizePixels = l * scale;
        double drawScale = 1.0;

        if (currentSizePixels < MIN_VEHICLE_PIXELS) {
            drawScale = MIN_VEHICLE_PIXELS / currentSizePixels;
        }

        double halfL = (l / 2.0) * drawScale;
        double halfW = (w / 2.0) * drawScale;

        if (drawScale > 2.0) {
            // too small for details: a colored body with a dark outline so it stands out from the road
            gc.setFill(car.getColor());
            gc.fillRoundRect(-halfL, -halfW, l * drawScale, w * drawScale, w * 0.5 * drawScale, w * 0.5 * drawScale);
            gc.setStroke(Color.BLACK);
            gc.setLineWidth(1.0 / scale);
            gc.strokeRoundRect(-halfL, -halfW, l * drawScale, w * drawScale, w * 0.5 * drawScale, w * 0.5 * drawScale);
            gc.restore();
            return;
        }

        gc.setFill(Color.BLACK);
        double wheelL = l * 0.2 * drawScale;
        double wheelW = w * 0.3 * drawScale;
        double wheelXOffset = l * 0.25 * drawScale;
        double wheelYOffset = w * 0.4 * drawScale;

        gc.fillRect(wheelXOffset - wheelL/2, -wheelYOffset - wheelW/2, wheelL, wheelW);
        gc.fillRect(wheelXOffset - wheelL/2, wheelYOffset - wheelW/2, wheelL, wheelW);
        gc.fillRect(-wheelXOffset - wheelL/2, -wheelYOffset - wheelW/2, wheelL, wheelW);
        gc.fillRect(-wheelXOffset - wheelL/2, wheelYOffset - wheelW/2, wheelL, wheelW);

        gc.setFill(car.getColor());
        gc.fillRoundRect(-halfL, -halfW, l * drawScale, w * drawScale, w*0.4*drawScale, w*0.4*drawScale);

        gc.setFill(Color.rgb(30, 30, 35));
        double cabinL = l * 0.6 * drawScale;
        double cabinW = w * 0.8 * drawScale;
        double cabinX = -(l * 0.05) * drawScale;
        gc.fillRoundRect(cabinX - cabinL/2, -cabinW/2, cabinL, cabinW, w*0.2, w*0.2);

        gc.setFill(car.getColor());
        double roofL = l * 0.35 * drawScale;
        double roofW = w * 0.7 * drawScale;
        gc.fillRoundRect(cabinX - roofL/2, -roofW/2, roofL, roofW, w*0.1, w*0.1);

        gc.setFill(Color.LIGHTYELLOW);
        double lightSize = w * 0.2 * drawScale;
        gc.fillOval(halfL - lightSize, -halfW + (w*0.1*drawScale), lightSize, lightSize);
        gc.fillOval(halfL - lightSize, halfW - (w*0.1*drawScale) - lightSize, lightSize, lightSize);

        gc.setFill(Color.RED);
        gc.fillOval(-halfL, -halfW + (w*0.1*drawScale), lightSize, lightSize);
        gc.fillOval(-halfL, halfW - (w*0.1*drawScale) - lightSize, lightSize, lightSize);

        gc.setFill(car.getColor());
        double mirrorL = l * 0.05 * drawScale;
        double mirrorW = w * 0.2 * drawScale;
        double mirrorX = l * 0.15 * drawScale;
        gc.fillOval(mirrorX, -halfW - mirrorW/2, mirrorL, mirrorW);
        gc.fillOval(mirrorX, halfW - mirrorW/2, mirrorL, mirrorW);

        gc.setStroke(Color.BLACK);
        gc.setLineWidth(0.5 / scale);
        gc.strokeRoundRect(-halfL, -halfW, l * drawScale, w * drawScale, w*0.4*drawScale, w*0.4*drawScale);

        gc.restore();
    }

    /**
     * Draws the stop line at the end of a controlled lane in the color of its signal.
     */
    private void drawSignal(GraphicsContext gc, TrafficLightWrapper.SignalPoint signal, double scale) {
        gc.save();
        gc.translate(signal.x, signal.y);
        gc.rotate(Math.toDegrees(signal.angle));

        double depth = Math.max(1.0, 3.0 / scale);
        double width = Math.max(signal.width, 4.0 / scale);
        gc.setFill(signalColor(signal.color));
        gc.fillRect(-depth, -width / 2.0, depth, width);

        gc.restore();
    }

    /**
     * A ring around all stop lines of the selected traffic light, with its name above it.
     */
    private void drawSelection(GraphicsContext gc, TrafficLightWrapper tls, double scale) {
        double cx = tls.getCenterX();
        double cy = tls.getCenterY();
        double radius = 8;
        for (TrafficLightWrapper.SignalPoint p : tls.getSignalPoints()) {
            radius = Math.max(radius, Math.hypot(p.x - cx, p.y - cy) + 6);
        }
        radius = Math.max(radius, 14 / scale);

        gc.setFill(COLOR_SELECTION.deriveColor(0, 1, 1, 0.12));
        gc.fillOval(cx - radius, cy - radius, 2 * radius, 2 * radius);
        gc.setStroke(COLOR_SELECTION);
        gc.setLineWidth(2.5 / scale);
        gc.strokeOval(cx - radius, cy - radius, 2 * radius, 2 * radius);

        // label in screen orientation (the map transform flips the y axis)
        gc.save();
        gc.translate(cx, cy + radius);
        gc.scale(1 / scale, -1 / scale);
        gc.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12));
        String name = tls.getDisplayName();
        double width = 7.2 * name.length() + 16;
        gc.setFill(COLOR_OVERLAY);
        gc.fillRoundRect(-width / 2, -30, width, 22, 8, 8);
        gc.setFill(COLOR_TEXT);
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);
        gc.fillText(name, 0, -19);
        gc.restore();
        gc.setTextAlign(TextAlignment.LEFT);
        gc.setTextBaseline(VPos.BASELINE);
    }

    /**
     * Colors every lane of an edge by the number of slow vehicles on it: yellow from 1, orange from 3, red from 6.
     */
    private void drawCongestion(GraphicsContext gc, double scale,
                                double minX, double maxX, double minY, double maxY) {
        if (lanesByEdge.isEmpty() || lanesByEdge.values().stream().mapToInt(List::size).sum() != controller.getMapEdges().size()) {
            Map<String, List<EdgeWrapper>> lanes = new HashMap<>();
            for (EdgeWrapper lane : controller.getMapEdges()) {
                int underscore = lane.getId().lastIndexOf('_');
                if (underscore > 0) lanes.computeIfAbsent(lane.getId().substring(0, underscore), k -> new java.util.ArrayList<>()).add(lane);
            }
            lanesByEdge = lanes;
        }
        gc.setLineCap(StrokeLineCap.BUTT);
        for (Map.Entry<String, Integer> entry : controller.getCongestion().entrySet()) {
            int level = -1;
            for (int i = 0; i < CONGESTION_LEVELS.length; i++) {
                if (entry.getValue() >= CONGESTION_LEVELS[i]) level = i;
            }
            if (level < 0) continue;
            gc.setStroke(CONGESTION_COLORS[level]);
            for (EdgeWrapper lane : lanesByEdge.getOrDefault(entry.getKey(), List.of())) {
                if (isVisible(lane, minX, maxX, minY, maxY)) strokeLane(gc, lane, lane.getWidth(), scale);
            }
        }
        gc.setLineCap(StrokeLineCap.ROUND);
    }

    private void drawClosedRoads(GraphicsContext gc, double scale) {
        double dash = Math.max(2.0, 6.0 / scale);
        for (EdgeWrapper lane : controller.getMapEdges()) {
            int underscore = lane.getId().lastIndexOf('_');
            if (underscore <= 0 || !controller.isRoadClosed(lane.getId().substring(0, underscore))) continue;
            gc.setLineCap(StrokeLineCap.BUTT);
            gc.setLineDashes((double[]) null);
            gc.setStroke(Color.WHITE);
            strokeLane(gc, lane, lane.getWidth() * 0.8, scale);
            gc.setStroke(COLOR_CLOSED);
            gc.setLineDashes(dash, dash);
            strokeLane(gc, lane, lane.getWidth() * 0.8, scale);
        }
        gc.setLineDashes((double[]) null);
        gc.setLineCap(StrokeLineCap.ROUND);
    }

    /** Legend of the heat map in the lower right corner. */
    private void drawCongestionLegend(GraphicsContext gc, double w, double h) {
        String[] labels = {"1-2", "3-5", "6+"};
        double boxW = 248;
        double x = w - boxW - 14;
        double y = h - 44;
        gc.setFill(COLOR_OVERLAY);
        gc.fillRoundRect(x, y, boxW, 32, 8, 8);
        gc.setFont(Font.font("Segoe UI", 11));
        gc.setFill(COLOR_TEXT);
        gc.fillText("Slow vehicles per road", x + 10, y + 20);
        for (int i = 0; i < labels.length; i++) {
            double lx = x + 132 + i * 38;
            gc.setFill(CONGESTION_COLORS[i].deriveColor(0, 1, 1, 1 / CONGESTION_COLORS[i].getOpacity()));
            gc.fillRoundRect(lx, y + 11, 10, 10, 3, 3);
            gc.setFill(COLOR_TEXT);
            gc.fillText(labels[i], lx + 13, y + 20);
        }
    }

    /**
     * The remaining route as a wide translucent band along the rightmost lane of each edge.
     */
    private void drawRoute(GraphicsContext gc, double scale) {
        if (laneById.size() != controller.getMapEdges().size()) {
            Map<String, EdgeWrapper> lanes = new HashMap<>();
            for (EdgeWrapper lane : controller.getMapEdges()) lanes.put(lane.getId(), lane);
            laneById = lanes;
        }
        gc.setStroke(COLOR_SELECTION.deriveColor(0, 1, 1, 0.55));
        gc.setLineWidth(Math.max(3.0, 5.0 / scale));
        gc.setLineCap(StrokeLineCap.ROUND);
        for (String edge : selectedRoute) {
            EdgeWrapper lane = laneById.get(edge + "_0");
            if (lane == null || lane.getShapePoints().size() < 2) continue;
            List<SumoPosition2D> points = lane.getShapePoints();
            gc.beginPath();
            gc.moveTo(points.get(0).x, points.get(0).y);
            for (int i = 1; i < points.size(); i++) gc.lineTo(points.get(i).x, points.get(i).y);
            gc.stroke();
        }
    }

    private static Color signalColor(Color state) {
        if (Color.RED.equals(state)) return COLOR_SIGNAL_RED;
        if (Color.YELLOW.equals(state) || Color.ORANGE.equals(state)) return COLOR_SIGNAL_YELLOW;
        if (Color.GREEN.equals(state) || Color.LIME.equals(state)) return COLOR_SIGNAL_GREEN;
        return COLOR_SIGNAL_OFF;
    }

    private void drawOverlay(GraphicsContext gc, int shownCars, int lanes, int trafficLights) {
        String[] lines = {
                "Vehicles shown   " + shownCars,
                "Lanes / signals  " + lanes + " / " + trafficLights,
                "Filter           " + controller.getActiveFilter(),
                "Closed roads     " + controller.getClosedRoads().size(),
        };
        gc.setFont(Font.font("Consolas", 12));
        double boxW = 230;
        double boxH = 16 + lines.length * 18;
        gc.setFill(COLOR_OVERLAY);
        gc.fillRoundRect(12, 12, boxW, boxH, 10, 10);
        gc.setFill(COLOR_TEXT);
        for (int i = 0; i < lines.length; i++) {
            gc.fillText(lines[i], 24, 34 + i * 18);
        }
    }

    /**
     * Scale bar in the lower left corner with a round length between 60 and 150 pixels.
     */
    private void drawScaleBar(GraphicsContext gc, double scale, double h) {
        double[] steps = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000};
        double meters = steps[steps.length - 1];
        for (double step : steps) {
            if (step * scale >= 60) {
                meters = step;
                break;
            }
        }
        double px = meters * scale;
        double x = 20;
        double y = h - 24;

        gc.setFill(COLOR_OVERLAY);
        gc.fillRoundRect(x - 8, y - 22, px + 16, 34, 8, 8);
        gc.setStroke(COLOR_TEXT);
        gc.setLineWidth(2);
        gc.strokeLine(x, y, x + px, y);
        gc.strokeLine(x, y - 5, x, y + 3);
        gc.strokeLine(x + px, y - 5, x + px, y + 3);
        gc.setFill(COLOR_TEXT);
        gc.setFont(Font.font("Segoe UI", 11));
        gc.fillText(meters >= 1000 ? String.format("%.0f km", meters / 1000) : String.format("%.0f m", meters), x, y - 8);
    }

    private boolean isVisible(EdgeWrapper edge, double minX, double maxX, double minY, double maxY) {
        if (edge.getShapePoints().isEmpty()) return false;
        return edge.getMinX() <= maxX && edge.getMaxX() >= minX && edge.getMinY() <= maxY && edge.getMaxY() >= minY;
    }
}
