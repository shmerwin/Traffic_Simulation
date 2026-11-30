package batch;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultWriterTest {

    private final RunResult result = new RunResult("maps/a.sumocfg", "fixed", 7, 1.0, 3600,
            new TripStatistics(10, 8, 2, 90.5, 20.25, 1.5, 30, 0.5), 1.234);

    @Test
    void csvHasHeaderAndOneRowPerRun() {
        String[] lines = ResultWriter.toCsv(List.of(result, result)).split("\n");

        assertEquals(3, lines.length);
        assertTrue(lines[0].startsWith("map,strategy,seed,scale,duration_s,departed,arrived,unfinished,throughput_veh_per_h"));
        assertTrue(lines[1].startsWith("maps/a.sumocfg,fixed,7,1.0,3600,10,8,2,8.0,90.5,20.25,1.5"));
    }

    @Test
    void jsonQuotesTextAndKeepsNumbers() {
        String json = ResultWriter.toJson(List.of(result));

        assertTrue(json.startsWith("[\n  {\"map\": \"maps/a.sumocfg\", \"strategy\": \"fixed\", \"seed\": 7"));
        assertTrue(json.contains("\"mean_waiting_time_s\": 20.25"));
        assertTrue(json.trim().endsWith("}\n]") || json.trim().endsWith("]"));
    }
}
