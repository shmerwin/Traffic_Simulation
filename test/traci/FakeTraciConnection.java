package traci;

import de.tudresden.sumo.subscription.SubscribtionVariable;
import de.tudresden.sumo.util.SumoCommand;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-memory stand-in for SUMO. Queries are matched by their encoded TraCI message,
 * so {@code answer(Lane.getAllowed("e_0"), ...)} only matches exactly that query.
 */
public class FakeTraciConnection implements TraciConnection {

    private final Map<String, Deque<Object>> answers = new HashMap<>();
    private final Set<String> failing = new HashSet<>();
    private final List<SumoCommand> setCommands = new ArrayList<>();
    private final Map<String, Integer> queryCounts = new HashMap<>();
    private final List<String> subscriptions = new ArrayList<>();
    private Runnable onTimestep = () -> {};
    private int steps;
    private boolean closed;

    private static String key(SumoCommand cmd) {
        // the encoded content holds variable, object id and parameters, but not the command domain
        return cmd.input1 + ":" + cmd.get_command().content().getStorageList();
    }

    /** Always answer the given query with this value. */
    public FakeTraciConnection answer(SumoCommand query, Object value) {
        Deque<Object> values = new ArrayDeque<>();
        values.add(value);
        answers.put(key(query), values);
        return this;
    }

    /** Answer the given query with these values in order; the last one is repeated. */
    public FakeTraciConnection answerInOrder(SumoCommand query, Object... values) {
        answers.put(key(query), new ArrayDeque<>(List.of(values)));
        return this;
    }

    /** Let the given query fail like SUMO does for invalid requests. */
    public FakeTraciConnection fail(SumoCommand query) {
        failing.add(key(query));
        return this;
    }

    public FakeTraciConnection onTimestep(Runnable action) {
        this.onTimestep = action;
        return this;
    }

    @Override
    public Object do_job_get(SumoCommand cmd) throws Exception {
        String key = key(cmd);
        queryCounts.merge(key, 1, Integer::sum);
        if (failing.contains(key)) {
            throw new Exception("SUMO error for query " + cmd.input1 + "/" + cmd.input2);
        }
        Deque<Object> values = answers.get(key);
        if (values == null) {
            throw new IllegalStateException("unexpected query " + cmd.input1 + "/" + cmd.input2 + " " + cmd.raw);
        }
        return values.size() > 1 ? values.poll() : values.peek();
    }

    @Override
    public void do_job_set(SumoCommand cmd) {
        setCommands.add(cmd);
    }

    @Override
    public void do_timestep() {
        steps++;
        onTimestep.run();
    }

    @Override
    public void close() {
        closed = true;
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    public List<SumoCommand> getSetCommands() { return setCommands; }

    /** Number of set commands with the given TraCI command and variable id. */
    public long countSets(int command, int variable) {
        return setCommands.stream().filter(c -> c.input1 == command && c.input2 == variable).count();
    }

    public int getSteps() { return steps; }

    /** How often exactly this query was sent. */
    public int queryCount(SumoCommand query) {
        return queryCounts.getOrDefault(key(query), 0);
    }

    @Override
    public void subscribe(SubscribtionVariable domain, String objectId, int... variables) {
        StringBuilder entry = new StringBuilder(domain + " " + objectId);
        for (int variable : variables) entry.append(' ').append(variable);
        subscriptions.add(entry.toString());
    }

    /** Subscriptions as "domain objectId variable...". */
    public List<String> getSubscriptions() { return subscriptions; }
}
