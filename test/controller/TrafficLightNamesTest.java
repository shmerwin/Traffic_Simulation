package controller;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrafficLightNamesTest {

    @Test
    void joinsDistinctStreetNamesInSignalOrder() {
        Map<String, String> names = TrafficLightNames.assign(Map.of(
                "J1", List.of("Zeil", "Zeil", "Hasengasse", "Zeil")));

        assertEquals("Zeil / Hasengasse", names.get("J1"));
    }

    @Test
    void fallsBackToTheIdWithoutStreetNames() {
        Map<String, String> names = TrafficLightNames.assign(Map.of(
                "cluster_1_2", Arrays.asList("", " ", null)));

        assertEquals("cluster_1_2", names.get("cluster_1_2"));
    }

    @Test
    void usesAtMostThreeStreets() {
        Map<String, String> names = TrafficLightNames.assign(Map.of(
                "J1", List.of("A", "B", "C", "D")));

        assertEquals("A / B / C", names.get("J1"));
    }

    @Test
    void numbersLightsWithTheSameStreets() {
        Map<String, String> names = TrafficLightNames.assign(Map.of(
                "b", List.of("Zeil", "Hasengasse"),
                "a", List.of("Zeil", "Hasengasse"),
                "c", List.of("Zeil", "Hasengasse"),
                "d", List.of("Mainzer Landstraße")));

        // numbering follows the id, so it is the same on every start
        assertEquals("Zeil / Hasengasse", names.get("a"));
        assertEquals("Zeil / Hasengasse (2)", names.get("b"));
        assertEquals("Zeil / Hasengasse (3)", names.get("c"));
        assertEquals("Mainzer Landstraße", names.get("d"));
    }
}
