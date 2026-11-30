package batch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TripStatisticsTest {

    @TempDir
    Path dir;

    static final String TRIPINFO = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tripinfos>
                <tripinfo id="a" depart="0.00" departDelay="1.00" arrival="100.00" duration="100.00" waitingTime="20.00" waitingCount="2" timeLoss="30.00"/>
                <tripinfo id="b" depart="10.00" departDelay="0.00" arrival="70.00" duration="60.00" waitingTime="0.00" waitingCount="0" timeLoss="5.00"/>
                <tripinfo id="c" depart="50.00" departDelay="2.00" arrival="-1.00" duration="-1.00" waitingTime="40.00" waitingCount="1" timeLoss="55.00"/>
                <tripinfo id="d" depart="-1.00" departDelay="9.00" arrival="-1.00" duration="-1.00" waitingTime="0.00" waitingCount="0" timeLoss="0.00"/>
            </tripinfos>
            """;

    @Test
    void travelTimeOnlyCountsArrivedVehicles() throws Exception {
        Path file = dir.resolve("tripinfo.xml");
        Files.writeString(file, TRIPINFO);

        TripStatistics s = TripStatistics.parse(file);

        assertEquals(3, s.departed());
        assertEquals(2, s.arrived());
        assertEquals(1, s.unfinished());
        assertEquals(80.0, s.meanTravelTime(), 1e-9);
    }

    @Test
    void waitingAndStopsIncludeUnfinishedVehicles() throws Exception {
        Path file = dir.resolve("tripinfo.xml");
        Files.writeString(file, TRIPINFO);

        TripStatistics s = TripStatistics.parse(file);

        assertEquals(20.0, s.meanWaitingTime(), 1e-9);
        assertEquals(1.0, s.meanStops(), 1e-9);
        assertEquals(30.0, s.meanTimeLoss(), 1e-9);
        assertEquals(1.0, s.meanDepartDelay(), 1e-9);
    }

    @Test
    void emptyOutputGivesZeros() throws Exception {
        Path file = dir.resolve("tripinfo.xml");
        Files.writeString(file, "<tripinfos/>");

        TripStatistics s = TripStatistics.parse(file);

        assertEquals(0, s.departed());
        assertEquals(0.0, s.meanWaitingTime());
    }
}
