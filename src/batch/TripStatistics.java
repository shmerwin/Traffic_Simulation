package batch;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Key figures computed from a SUMO {@code --tripinfo-output} file written with
 * {@code --tripinfo-output.write-unfinished}.
 * <ul>
 *     <li>travel time and throughput only count vehicles that arrived</li>
 *     <li>waiting time, stops and time loss count every vehicle that entered the network,
 *         so vehicles stuck at a red light at the end still count</li>
 * </ul>
 */
public record TripStatistics(int departed, int arrived, int unfinished,
                             double meanTravelTime, double meanWaitingTime,
                             double meanStops, double meanTimeLoss, double meanDepartDelay) {

    public static TripStatistics parse(Path tripinfoFile) throws Exception {
        try (InputStream in = Files.newInputStream(tripinfoFile)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Document doc = factory.newDocumentBuilder().parse(in);
            return fromDocument(doc);
        }
    }

    static TripStatistics fromDocument(Document doc) {
        NodeList trips = doc.getElementsByTagName("tripinfo");
        int departed = 0, arrived = 0;
        double travel = 0, waiting = 0, stops = 0, timeLoss = 0, departDelay = 0;

        for (int i = 0; i < trips.getLength(); i++) {
            Element trip = (Element) trips.item(i);
            if (number(trip, "depart") < 0) continue; // never entered the network
            departed++;
            waiting += number(trip, "waitingTime");
            stops += number(trip, "waitingCount");
            timeLoss += number(trip, "timeLoss");
            departDelay += number(trip, "departDelay");

            if (number(trip, "arrival") >= 0) {
                arrived++;
                travel += number(trip, "duration");
            }
        }
        return new TripStatistics(departed, arrived, departed - arrived,
                mean(travel, arrived), mean(waiting, departed), mean(stops, departed),
                mean(timeLoss, departed), mean(departDelay, departed));
    }

    private static double number(Element e, String attribute) {
        String value = e.getAttribute(attribute);
        return value.isEmpty() ? 0.0 : Double.parseDouble(value);
    }

    private static double mean(double sum, int count) {
        return count == 0 ? 0.0 : sum / count;
    }
}
