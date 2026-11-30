package controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportExporterTest {

    @TempDir
    Path dir;

    private final ReportExporter.Snapshot snapshot = new ReportExporter.Snapshot(
            "2026-01-01T00:00:00Z", "sumo", "maps/a,b.sumocfg", 42, "All", 3, 27.5,
            List.of(10.0, 20.25), 2, 60);

    @Test
    void csvContainsSummaryAndSpeedHistory() throws Exception {
        File file = dir.resolve("report.csv").toFile();

        new ReportExporter().writeCsv(file, snapshot);

        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        assertEquals("key,value", lines.get(0));
        assertTrue(lines.contains("config_file,\"maps/a,b.sumocfg\""));
        assertTrue(lines.contains("current_step,42"));
        assertTrue(lines.contains("current_avg_speed_kmh,27.500"));
        assertTrue(lines.contains("index,avg_speed_kmh"));
        assertTrue(lines.contains("1,20.250"));
    }

    @Test
    void csvEscapingQuotesSpecialCharacters() {
        assertEquals("plain", ReportExporter.csvEscape("plain"));
        assertEquals("\"a \"\"b\"\"\"", ReportExporter.csvEscape("a \"b\""));
        assertEquals("", ReportExporter.csvEscape(null));
    }

    @Test
    void pdfIsWritten() throws Exception {
        File file = dir.resolve("report.pdf").toFile();

        new ReportExporter().writePdf(file, snapshot);

        byte[] bytes = Files.readAllBytes(file.toPath());
        assertTrue(new String(bytes, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF"));
    }
}
