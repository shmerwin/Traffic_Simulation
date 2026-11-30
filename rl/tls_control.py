"""Traffic light control rules shared by training and evaluation.

This mirrors the Java classes strategy.PhaseTracker, strategy.ControlledLanes and
strategy.QLearningPolicy, so a Q-table trained here behaves the same in the Java batch mode:

* when a green phase starts, its remaining duration is set very high, so only the agent ends it
* ending a green phase means switching to the next phase (yellow); SUMO runs yellow normally
* decisions happen after MIN_GREEN seconds of green and then every DECISION_INTERVAL seconds
* after MAX_GREEN seconds the light always switches
"""

MIN_GREEN = 5
DECISION_INTERVAL = 5
MAX_GREEN = 90
QUEUE_THRESHOLDS = (1, 4, 8, 15)   # halting vehicles: 0 | 1-3 | 4-7 | 8-14 | 15+
TIME_THRESHOLDS = (10, 20, 30, 45)  # seconds of green: <10 | 10-19 | 20-29 | 30-44 | 45+
HOLD_SECONDS = 100_000

KEEP, SWITCH = 0, 1


def bucket(value, thresholds):
    for i, t in enumerate(thresholds):
        if value < t:
            return i
    return len(thresholds)


def is_green(state):
    if any(c in "yY" for c in state):
        return False
    return any(c in "gG" for c in state)


class Light:
    """One traffic light: its lanes and the start of the current phase."""

    def __init__(self, traci, tls_id):
        self.traci = traci
        self.id = tls_id
        self.link_lanes = list(traci.trafficlight.getControlledLanes(tls_id))
        self.lanes = list(dict.fromkeys(self.link_lanes))  # distinct, in signal order
        self.num_phases = len(traci.trafficlight.getAllProgramLogics(tls_id)[0].phases)
        self.phase = None
        self.phase_start = 0.0

    def state(self):
        return self.traci.trafficlight.getRedYellowGreenState(self.id)

    def update(self, sim_time):
        """Call once per step. Detects phase changes and holds new green phases."""
        current = self.traci.trafficlight.getPhase(self.id)
        if current != self.phase:
            self.phase = current
            self.phase_start = sim_time
            if is_green(self.state()):
                self.traci.trafficlight.setPhaseDuration(self.id, HOLD_SECONDS)

    def green_time(self, sim_time):
        return sim_time - self.phase_start

    def switch(self, sim_time):
        self.phase = (self.phase + 1) % self.num_phases
        self.traci.trafficlight.setPhase(self.id, self.phase)
        self.phase_start = sim_time

    def green_and_red_lanes(self):
        state = self.state()
        green = {lane for lane, c in zip(self.link_lanes, state) if c in "gG"}
        red = [lane for lane in self.lanes if lane not in green]
        return [lane for lane in self.lanes if lane in green], red

    def halting(self, lanes):
        return sum(self.traci.lane.getLastStepHaltingNumber(lane) for lane in lanes)

    def decision_due(self, sim_time):
        """None if no decision is due, 'max' if green must end, 'decide' at a decision point."""
        if not is_green(self.state()):
            return None
        green = round(self.green_time(sim_time))
        if green < MIN_GREEN:
            return None
        if green >= MAX_GREEN:
            return "max"
        if (green - MIN_GREEN) % DECISION_INTERVAL != 0:
            return None
        return "decide"

    def observe(self, sim_time):
        green_lanes, red_lanes = self.green_and_red_lanes()
        return (self.phase,
                bucket(self.halting(green_lanes), QUEUE_THRESHOLDS),
                bucket(self.halting(red_lanes), QUEUE_THRESHOLDS),
                bucket(round(self.green_time(sim_time)), TIME_THRESHOLDS))

    def total_halting(self):
        return self.halting(self.lanes)
