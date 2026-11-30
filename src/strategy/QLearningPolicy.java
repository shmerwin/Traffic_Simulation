package strategy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A Q-table trained by {@code rl/train_qlearning.py}, stored as CSV.
 * <pre>
 * # min_green=5
 * # decision_interval=5
 * # max_green=90
 * # queue_thresholds=1,4,8,15
 * # time_thresholds=10,20,30,45
 * phase,green_queue,red_queue,green_time,q_keep,q_switch,visits
 * 0,1,2,0,-3.1,-2.4,17
 * </pre>
 * The state is (phase index, bucket of halting vehicles on green lanes, bucket of halting vehicles on red lanes,
 * bucket of the time spent in green). The actions are "keep green" and "switch".
 */
public class QLearningPolicy {

    public static final int KEEP = 0;
    public static final int SWITCH = 1;

    private final double minGreen;
    private final double decisionInterval;
    private final double maxGreen;
    private final int[] queueThresholds;
    private final int[] timeThresholds;
    private final Map<String, double[]> q;

    QLearningPolicy(double minGreen, double decisionInterval, double maxGreen,
                    int[] queueThresholds, int[] timeThresholds, Map<String, double[]> q) {
        this.minGreen = minGreen;
        this.decisionInterval = decisionInterval;
        this.maxGreen = maxGreen;
        this.queueThresholds = queueThresholds;
        this.timeThresholds = timeThresholds;
        this.q = q;
    }

    public static QLearningPolicy load(Path file) throws IOException {
        Map<String, String> params = new HashMap<>();
        Map<String, double[]> q = new HashMap<>();
        boolean header = true;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                String[] kv = line.substring(1).split("=", 2);
                if (kv.length == 2) params.put(kv[0].trim(), kv[1].trim());
                continue;
            }
            if (header) { // column names
                header = false;
                continue;
            }
            String[] c = line.split(",");
            String key = c[0] + "," + c[1] + "," + c[2] + "," + c[3];
            q.put(key, new double[]{Double.parseDouble(c[4]), Double.parseDouble(c[5])});
        }
        return new QLearningPolicy(
                Double.parseDouble(param(params, "min_green")),
                Double.parseDouble(param(params, "decision_interval")),
                Double.parseDouble(param(params, "max_green")),
                ints(param(params, "queue_thresholds")),
                ints(param(params, "time_thresholds")),
                q);
    }

    private static String param(Map<String, String> params, String key) {
        String value = params.get(key);
        if (value == null) throw new IllegalArgumentException("Policy file is missing parameter '" + key + "'");
        return value;
    }

    private static int[] ints(String csv) {
        List<Integer> values = new ArrayList<>();
        for (String s : csv.split(",")) values.add(Integer.parseInt(s.trim()));
        return values.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Index of the first threshold the value is below; values above all thresholds get the last bucket. */
    static int bucket(double value, int[] thresholds) {
        for (int i = 0; i < thresholds.length; i++) {
            if (value < thresholds[i]) return i;
        }
        return thresholds.length;
    }

    public String stateKey(int phase, int greenQueue, int redQueue, double greenTime) {
        return phase + "," + bucket(greenQueue, queueThresholds) + "," + bucket(redQueue, queueThresholds)
                + "," + bucket(greenTime, timeThresholds);
    }

    /**
     * Greedy action; unknown states and ties keep the current green (same as the training code).
     */
    public int action(String stateKey) {
        double[] values = q.get(stateKey);
        if (values == null) return KEEP;
        return values[SWITCH] > values[KEEP] ? SWITCH : KEEP;
    }

    public double minGreen() { return minGreen; }
    public double decisionInterval() { return decisionInterval; }
    public double maxGreen() { return maxGreen; }
    public int stateCount() { return q.size(); }
}
