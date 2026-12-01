package traci;

import de.tudresden.sumo.cmd.Lane;
import de.tudresden.sumo.cmd.Trafficlight;
import de.tudresden.sumo.cmd.Vehicle;
import de.tudresden.sumo.config.Constants;
import de.tudresden.sumo.objects.SumoObject;
import de.tudresden.sumo.objects.SumoPosition2D;
import de.tudresden.sumo.objects.SumoPrimitive;
import de.tudresden.sumo.subscription.ResponseType;
import de.tudresden.sumo.subscription.SubscriptionObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SubscriptionCacheTest {

    private final SubscriptionCache cache = new SubscriptionCache();

    /** What TraaS hands to the observer for one subscribed variable. */
    private static SubscriptionObject result(String id, ResponseType type, int variable, SumoObject value) {
        return result(id, type, variable, 0, value);
    }

    private static SubscriptionObject result(String id, ResponseType type, int variable, int status, SumoObject value) {
        SubscriptionObject result = new SubscriptionObject(id, type, variable, status, 0, value);
        result.variable = variable;
        result.status = status;
        return result;
    }

    @BeforeEach
    void stepWithResults() {
        cache.newStep();
        cache.update(null, result("car", ResponseType.VEHICLE_VARIABLE, Constants.VAR_SPEED, new SumoPrimitive(12.5)));
        cache.update(null, result("car", ResponseType.VEHICLE_VARIABLE, Constants.VAR_POSITION, new SumoPosition2D(3, 4)));
        cache.update(null, result("J1", ResponseType.TL_VARIABLE, Constants.TL_CURRENT_PHASE, new SumoPrimitive(2)));
        cache.update(null, result("a_0", ResponseType.LANE_VARIABLE, Constants.LAST_STEP_VEHICLE_HALTING_NUMBER, new SumoPrimitive(7)));
    }

    @Test
    void answersQueriesForSubscribedVariables() {
        assertEquals(12.5, cache.lookup(Vehicle.getSpeed("car")));
        assertEquals(3.0, ((SumoPosition2D) cache.lookup(Vehicle.getPosition("car"))).x);
        assertEquals(2, cache.lookup(Trafficlight.getPhase("J1")));
        assertEquals(7, cache.lookup(Lane.getLastStepHaltingNumber("a_0")));
    }

    @Test
    void doesNotAnswerOtherObjectsOrVariables() {
        assertNull(cache.lookup(Vehicle.getSpeed("other")));
        assertNull(cache.lookup(Vehicle.getAngle("car")));
        // same id, different domain
        assertNull(cache.lookup(Lane.getLastStepHaltingNumber("car")));
    }

    @Test
    void valuesOnlyLiveForOneStep() {
        cache.newStep();
        assertNull(cache.lookup(Vehicle.getSpeed("car")));
    }

    @Test
    void setCommandDropsTheValuesOfThatObject() {
        cache.invalidate(Trafficlight.setPhase("J1", 3));

        assertNull(cache.lookup(Trafficlight.getPhase("J1")));
        assertEquals(12.5, cache.lookup(Vehicle.getSpeed("car")), "other objects are kept");
    }

    @Test
    void ignoresFailedResults() {
        cache.update(null, result("bus", ResponseType.VEHICLE_VARIABLE, Constants.VAR_SPEED, 0xff, new SumoPrimitive(1.0)));
        assertNull(cache.lookup(Vehicle.getSpeed("bus")));
    }
}
