package batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BatchConfigTest {

    @TempDir
    Path dir;

    @Test
    void readsListsAndOverrides() throws Exception {
        Path file = dir.resolve("s.properties");
        Files.writeString(file, """
                map=maps/x.sumocfg
                duration=600
                scale=1.5
                seeds=1, 2,3
                strategies=fixed,adaptive
                output=out/r.json
                """);

        BatchConfig c = BatchConfig.load(file, List.of("seeds=7", "sumo=/opt/sumo/bin/sumo"));

        assertEquals("maps/x.sumocfg", c.map());
        assertEquals(600, c.durationSeconds());
        assertEquals(1.5, c.scale());
        assertEquals(List.of(7L), c.seeds());
        assertEquals(List.of("fixed", "adaptive"), c.strategies());
        assertEquals(Path.of("out/r.json"), c.output());
        assertEquals("/opt/sumo/bin/sumo", c.sumoBinary());
        assertEquals(2, c.runCount());
    }

    @Test
    void hasDefaultsAndSingularKeys() {
        Properties p = new Properties();
        p.setProperty("map", "m.sumocfg");
        p.setProperty("seed", "5");
        p.setProperty("strategy", "adaptive");

        BatchConfig c = BatchConfig.fromProperties(p);

        assertEquals(3600, c.durationSeconds());
        assertEquals(1.0, c.scale());
        assertEquals(List.of(5L), c.seeds());
        assertEquals(List.of("adaptive"), c.strategies());
        assertEquals("sumo", c.sumoBinary());
    }

    @Test
    void rejectsInvalidConfigurations() {
        assertThrows(IllegalArgumentException.class, () -> BatchConfig.fromProperties(new Properties()));

        Properties p = new Properties();
        p.setProperty("map", "m.sumocfg");
        p.setProperty("duration", "0");
        assertThrows(IllegalArgumentException.class, () -> BatchConfig.fromProperties(p));

        assertThrows(java.io.IOException.class, () -> BatchConfig.load(dir.resolve("missing.properties"), List.of()));
    }

    @Test
    void rejectsOverridesWithoutValue() throws Exception {
        Path file = dir.resolve("s.properties");
        Files.writeString(file, "map=m.sumocfg\n");

        assertThrows(IllegalArgumentException.class, () -> BatchConfig.load(file, List.of("novalue")));
    }
}
