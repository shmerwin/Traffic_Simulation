package view;

import controller.SimulationController;
import javafx.scene.chart.*;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.geometry.Insets;
import model.VehicleWrapper;
import java.util.List;
import java.util.Map;


/**
 * Panel for live statistics
 */
public class FxStatisticsPanel extends VBox {

    private SimulationController controller;
    private Label avgSpeedLabel;
    private Label totalVehiclesLabel;


    //speedchart
    private LineChart<Number, Number> lineChart;
    private XYChart.Series<Number, Number> speedSeries;

    // waiting vehicles and arrivals per minute over time
    private LineChart<Number, Number> waitingChart;
    private XYChart.Series<Number, Number> waitingSeries;
    private LineChart<Number, Number> throughputChart;
    private XYChart.Series<Number, Number> throughputSeries;

    // Travel time distribution chart
    private BarChart<String, Number> travelTimeChart;
    private XYChart.Series<String, Number> distributionSeries;
    // VehicleEdgeDensity chart
    private BarChart<String, Number> edgeDensityChart;
    private XYChart.Series<String, Number> edgeDensitySeries;


    public FxStatisticsPanel(SimulationController controller) {
        this.controller = controller;
        setSpacing(10);
        setPadding(new Insets(10));

        avgSpeedLabel = new Label("0.0 km/h");
        totalVehiclesLabel = new Label("0");

        setupSpeedChart();
        waitingSeries = new XYChart.Series<>();
        waitingChart = lineChart("Waiting Vehicles", "vehicles", waitingSeries);
        throughputSeries = new XYChart.Series<>();
        throughputChart = lineChart("Arrivals per Minute", "veh/min", throughputSeries);
        setupHistogram();


        // Top section: labels
        HBox topSection = new HBox(10);
        topSection.getChildren().addAll(tile(avgSpeedLabel, "Average speed"), tile(totalVehiclesLabel, "Vehicles"));

        // Middle section: charts (grows to fill space)
        VBox chartsSection = new VBox(10);
        chartsSection.getChildren().addAll(lineChart, waitingChart, throughputChart, travelTimeChart, edgeDensityChart);
        VBox.setVgrow(chartsSection, Priority.ALWAYS);


        // Bottom section: empty space on left, buttons on right
        HBox bottomSection = new HBox();
        bottomSection.setSpacing(10);
        bottomSection.setPadding(new Insets(10, 0, 0, 0));

        VBox spacer = new VBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        bottomSection.getChildren().addAll(spacer);

        // Assemble everything
        getChildren().addAll(topSection, chartsSection, bottomSection);
    }

    /** A small box with a big value and a caption below. */
    private static VBox tile(Label value, String caption) {
        value.getStyleClass().add("stat-value");
        Label captionLabel = new Label(caption);
        captionLabel.getStyleClass().add("stat-caption");
        VBox tile = new VBox(2, value, captionLabel);
        tile.getStyleClass().add("stat-tile");
        HBox.setHgrow(tile, Priority.ALWAYS);
        tile.setMaxWidth(Double.MAX_VALUE);
        return tile;
    }

    /** A line chart over the last 200 steps without point markers or legend. */
    private static LineChart<Number, Number> lineChart(String title, String unit, XYChart.Series<Number, Number> series) {
        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel("Steps");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel(unit);
        LineChart<Number, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.setTitle(title);
        chart.setAnimated(false);
        chart.setCreateSymbols(false);
        chart.setLegendVisible(false);
        chart.setPrefHeight(180);
        chart.getData().add(series);
        return chart;
    }

    private static void fill(XYChart.Series<Number, Number> series, List<? extends Number> values) {
        List<XYChart.Data<Number, Number>> points = new java.util.ArrayList<>(values.size());
        for (int i = 0; i < values.size(); i++) points.add(new XYChart.Data<>(i, values.get(i)));
        series.getData().setAll(points);
    }

    private void setupSpeedChart() {
        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel("Steps");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("km/h");

        lineChart = new LineChart<>(xAxis, yAxis);
        lineChart.setTitle("Speed History");
        lineChart.setAnimated(false);
        lineChart.setCreateSymbols(false);
        lineChart.setLegendVisible(false);
        lineChart.setPrefHeight(200);

        speedSeries = new XYChart.Series<>();
        speedSeries.setName("Avg Speed");
        lineChart.getData().add(speedSeries);
    }

    private void setupHistogram() {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Travel Time");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Number of Vehicles");

        travelTimeChart = new BarChart<>(xAxis, yAxis);
        travelTimeChart.setTitle("Travel Time Distribution");
        travelTimeChart.setAnimated(false);
        travelTimeChart.setLegendVisible(false);
        travelTimeChart.setPrefHeight(250);

        distributionSeries = new XYChart.Series<>();
        distributionSeries.setName("Vehicles");
        travelTimeChart.getData().add(distributionSeries);

        CategoryAxis edgeXAxis = new CategoryAxis();
        edgeXAxis.setLabel("Vehicles per Edge");

        NumberAxis edgeYAxis = new NumberAxis();
        edgeYAxis.setLabel("Number of Edges");

        edgeDensityChart = new BarChart<>(edgeXAxis, edgeYAxis);
        edgeDensityChart.setTitle("Vehicle Density per Edge");
        edgeDensityChart.setAnimated(false);
        edgeDensityChart.setLegendVisible(false);
        edgeDensityChart.setPrefHeight(250);

        edgeDensitySeries = new XYChart.Series<>();
        edgeDensitySeries.setName("Edges");
        edgeDensityChart.getData().add(edgeDensitySeries);

    }

    public void update() {
        if (controller == null) return;


        double avgSpeed = controller.getCurrentAvgSpeed();
        Map<String, VehicleWrapper> vehicles = controller.getActiveVehicles();
        List<Double> history = controller.getSpeedHistory();

        avgSpeedLabel.setText(String.format("%.1f km/h", avgSpeed));
        totalVehiclesLabel.setText(String.valueOf(vehicles.size()));

        // speed chart
        speedSeries.getData().clear();
        for (int i = 0; i < history.size(); i++) {
            speedSeries.getData().add(new XYChart.Data<>(i, history.get(i)));
        }

        fill(waitingSeries, controller.getWaitingHistory());
        fill(throughputSeries, controller.getThroughputHistory());

        // TravelTime chart
        int[] bins = controller.getTravelTimeBins();
        String[] labels = {"<30s", "1m", "2m", "5m", ">5m"};


        distributionSeries.getData().clear();
        for (int i = 0; i < bins.length; i++) {
            distributionSeries.getData().add(new XYChart.Data<>(labels[i], bins[i]));
        }

        // VehicleEdgeDensity chart
        int[] EdgeBins = controller.getEdgeDensityBins();
        String[] EdgeLabels = {"0", "1", "2", "3-5", "6-10", "11+"};

        edgeDensitySeries.getData().clear();
        for (int i = 0; i < EdgeBins.length; i++) {
            edgeDensitySeries.getData().add(new XYChart.Data<>(EdgeLabels[i], EdgeBins[i]));
        }

    }
}