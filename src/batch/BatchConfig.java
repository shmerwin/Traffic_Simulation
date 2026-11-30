package batch;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Scenario description for a headless batch run, read from a {@code .properties} file.
 * <pre>
 * map=sumofiles/intersection/intersection.sumocfg
 * duration=3600
 * scale=1.0
 * seeds=1,2,3
 * strategies=fixed,adaptive
 * output=results/intersection.csv
 * </pre>
 * Every combination of seed and strategy is one run.
 */
public record BatchConfig(String sumoBinary, String map, int durationSeconds, double scale,
                          List<Long> seeds, List<String> strategies, Path output,
                          Properties properties) {

    public static BatchConfig load(Path file, List<String> overrides) throws IOException {
        Properties p = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(reader);
        }
        for (String override : overrides) {
            int eq = override.indexOf('=');
            if (eq <= 0) throw new IllegalArgumentException("Expected key=value but got '" + override + "'");
            p.setProperty(override.substring(0, eq).trim(), override.substring(eq + 1).trim());
        }
        return fromProperties(p);
    }

    public static BatchConfig fromProperties(Properties p) {
        String map = required(p, "map");
        int duration = Integer.parseInt(p.getProperty("duration", "3600").trim());
        double scale = Double.parseDouble(p.getProperty("scale", "1.0").trim());
        if (duration <= 0) throw new IllegalArgumentException("duration must be positive");
        if (scale <= 0) throw new IllegalArgumentException("scale must be positive");

        List<Long> seeds = new ArrayList<>();
        for (String s : list(p.getProperty("seeds", p.getProperty("seed", "42")))) {
            seeds.add(Long.parseLong(s));
        }
        List<String> strategies = list(p.getProperty("strategies", p.getProperty("strategy", "fixed")));
        Path output = Path.of(p.getProperty("output", "results/batch.csv").trim());
        String sumo = p.getProperty("sumo", "sumo").trim();

        return new BatchConfig(sumo, map, duration, scale, List.copyOf(seeds), List.copyOf(strategies), output, p);
    }

    private static String required(Properties p, String key) {
        String value = p.getProperty(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing required key '" + key + "'");
        return value.trim();
    }

    private static List<String> list(String value) {
        List<String> out = new ArrayList<>();
        for (String part : value.split(",")) {
            if (!part.isBlank()) out.add(part.trim());
        }
        if (out.isEmpty()) throw new IllegalArgumentException("Empty list: '" + value + "'");
        return out;
    }

    public int runCount() {
        return seeds.size() * strategies.size();
    }
}
