package batch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Writes batch results as CSV (one row per run) or JSON (array of objects), chosen by the file extension.
 */
public final class ResultWriter {

    private ResultWriter() {
    }

    public static void write(Path file, List<RunResult> results) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);

        String content = file.toString().toLowerCase().endsWith(".json") ? toJson(results) : toCsv(results);
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    static String toCsv(List<RunResult> results) {
        if (results.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", results.get(0).columns().keySet())).append('\n');
        for (RunResult r : results) {
            sb.append(r.columns().values().stream().map(ResultWriter::csvValue).collect(Collectors.joining(",")))
                    .append('\n');
        }
        return sb.toString();
    }

    static String toJson(List<RunResult> results) {
        StringBuilder sb = new StringBuilder("[\n");
        for (int i = 0; i < results.size(); i++) {
            sb.append("  {");
            int j = 0;
            for (Map.Entry<String, Object> e : results.get(i).columns().entrySet()) {
                if (j++ > 0) sb.append(", ");
                sb.append('"').append(e.getKey()).append("\": ").append(jsonValue(e.getValue()));
            }
            sb.append(i < results.size() - 1 ? "},\n" : "}\n");
        }
        return sb.append("]\n").toString();
    }

    private static String csvValue(Object value) {
        String s = String.valueOf(value);
        if (s.contains(",") || s.contains("\"")) return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    private static String jsonValue(Object value) {
        if (value instanceof Number) return value.toString();
        String s = String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\"");
        return "\"" + s + "\"";
    }
}
