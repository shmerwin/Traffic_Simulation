package controller;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Writes the CSV and PDF simulation reports from a snapshot taken by the controller.
 * No TraCI access happens here, so the files are written without holding the TraCI lock.
 */
public class ReportExporter {

    /**
     * Values captured under the TraCI lock at export time.
     */
    public record Snapshot(String exportTimeUtc, String sumoBinary, String configFile, long step,
                           String filter, int vehicleCount, double avgSpeedKmh, List<Double> speedHistory,
                           int trafficLightCount, long runtimeSeconds) {
    }

    /**
     * Export a CSV report (one file) containing Summary (key,value) and Speed history (index,avg_speed_kmh)
     */
    public void writeCsv(File file, Snapshot s) throws IOException {
        if (file == null) throw new IllegalArgumentException("file is null");

        try (BufferedWriter w = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {

            // Summary section
            w.write("key,value\n");
            w.write("export_time_utc," + csvEscape(s.exportTimeUtc()) + "\n");
            w.write("sumo_binary," + csvEscape(s.sumoBinary()) + "\n");
            w.write("config_file," + csvEscape(s.configFile()) + "\n");
            w.write("current_step," + s.step() + "\n");
            w.write("active_filter," + csvEscape(s.filter()) + "\n");
            w.write("active_vehicle_count," + s.vehicleCount() + "\n");
            w.write(String.format(Locale.US, "current_avg_speed_kmh,%.3f\n", s.avgSpeedKmh()));

            // Blank line between sections (Excel-friendly)
            w.write("\n");

            // Speed history section
            List<Double> hist = s.speedHistory();
            w.write("index,avg_speed_kmh\n");
            for (int i = 0; i < hist.size(); i++) {
                w.write(i + "," + String.format(Locale.US, "%.3f", hist.get(i)) + "\n");
            }
        }
    }

    public void writePdf(File file, Snapshot s) throws IOException {
        if (file == null) throw new IllegalArgumentException("file is null");

        List<String> lines = new ArrayList<>();
        lines.add("Config: " + s.configFile());
        lines.add("Step: " + s.step());
        lines.add("Runtime (s): " + s.runtimeSeconds());
        lines.add("Active filter: " + s.filter());
        lines.add("Active vehicles: " + s.vehicleCount());
        lines.add("Traffic lights: " + s.trafficLightCount());
        lines.add(String.format(Locale.US, "Current avg speed (km/h): %.2f", s.avgSpeedKmh()));

        // PDFBox writing
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float x = 50;
                float y = 780;

                // Title
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 16);
                cs.newLineAtOffset(x, y);
                cs.showText("Traffic Simulation Report");
                cs.endText();

                y -= 28;

                // Body
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                for (String line : lines) {
                    cs.beginText();
                    cs.newLineAtOffset(x, y);
                    cs.showText(line);
                    cs.endText();
                    y -= 14;
                }
            }

            doc.save(file);
        }
    }

    static String csvEscape(String s) {
        if (s == null) return "";
        boolean needQuotes = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        String out = s.replace("\"", "\"\"");
        return needQuotes ? ("\"" + out + "\"") : out;
    }
}
