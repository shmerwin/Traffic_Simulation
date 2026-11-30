package strategy;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhaseTrackerTest {

    @Test
    void greenPhasesHaveGreenAndNoYellow() {
        assertTrue(PhaseTracker.isGreen("GGgrrr"));
        assertTrue(PhaseTracker.isGreen("rrrG"));
        assertFalse(PhaseTracker.isGreen("yyyrrr"));
        assertFalse(PhaseTracker.isGreen("GGyrrr"));
        assertFalse(PhaseTracker.isGreen("rrrr"));
        assertFalse(PhaseTracker.isGreen(""));
    }

    @Test
    void laneIsGreenIfAnyOfItsSignalsIsGreen() {
        // lane a has two signals (straight + left), lane b one
        ControlledLanes lanes = new ControlledLanes(List.of("a", "a", "b"));

        assertEquals(List.of("a", "b"), lanes.lanes());
        assertEquals(Set.of("a"), lanes.greenLanes("rGr"));
        assertEquals(List.of("b"), lanes.redLanes("rGr"));
        assertEquals(List.of("a", "b"), lanes.redLanes("yyr"));
    }
}
