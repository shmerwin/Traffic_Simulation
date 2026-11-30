"""Tabular Q-learning for the traffic lights of a SUMO scenario.

Every traffic light acts on its own but all share one Q-table. At each decision point the agent
chooses "keep green" or "switch". The reward between two decisions is minus the number of halting
vehicles on the light's incoming lanes, summed over the steps in between (divided by 10).

Training uses seeds 1000, 1001, ... so it never sees the seeds used in the comparison (1-10).

    python rl/train_qlearning.py --episodes 80
writes rl/policy/qtable.csv (read by the Java strategy "rl") and rl/policy/training_log.csv.
"""

import argparse
import csv
import os
import random
import shutil
import sys
import time
from collections import defaultdict

import tls_control as tc

try:
    import traci
except ImportError:
    sys.exit("traci is missing: pip install -r rl/requirements.txt")


def find_sumo(binary):
    if binary:
        return binary
    for candidate in (shutil.which("sumo"),
                      os.path.join(os.environ.get("SUMO_HOME", ""), "bin", "sumo")):
        if candidate and (os.path.exists(candidate) or os.path.exists(candidate + ".exe")):
            return candidate
    sys.exit("SUMO not found: put it on the PATH, set SUMO_HOME or pass --sumo")


def run_episode(args, q, seed, epsilon, learn=True):
    """One simulation. Returns the mean number of halting vehicles per step and the summed reward."""
    traci.start([args.sumo, "-c", args.config, "--seed", str(seed), "--scale", str(args.scale),
                 "--end", str(args.duration), "--no-step-log", "true", "--no-warnings", "true",
                 "--duration-log.disable", "true"])
    lights = [tc.Light(traci, tls_id) for tls_id in traci.trafficlight.getIDList()]
    pending = {}                      # light id -> (state, action) waiting for its reward
    reward_sum = defaultdict(float)   # light id -> reward collected since the last decision
    total_reward = 0.0
    steps = 0

    sim_time = 0.0
    while sim_time < args.duration:
        traci.simulationStep()
        sim_time = traci.simulation.getTime()
        steps += 1

        for light in lights:
            light.update(sim_time)
            r = -light.total_halting() / 10.0
            reward_sum[light.id] += r
            total_reward += r

            due = light.decision_due(sim_time)
            if due == "max":
                light.switch(sim_time)
                continue
            if due != "decide":
                continue

            state = light.observe(sim_time)
            if learn and light.id in pending:
                prev_state, prev_action = pending[light.id]
                target = reward_sum[light.id] + args.gamma * max(q[state])
                q[prev_state][prev_action] += args.alpha * (target - q[prev_state][prev_action])
            reward_sum[light.id] = 0.0

            if random.random() < epsilon:
                action = random.choice((tc.KEEP, tc.SWITCH))
            else:
                action = tc.SWITCH if q[state][tc.SWITCH] > q[state][tc.KEEP] else tc.KEEP
            visits[state] += 1
            pending[light.id] = (state, action)
            if action == tc.SWITCH:
                light.switch(sim_time)

    traci.close()
    return -total_reward * 10.0 / max(1, steps), total_reward


def save_policy(q, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="", encoding="utf-8") as f:
        f.write(f"# min_green={tc.MIN_GREEN}\n")
        f.write(f"# decision_interval={tc.DECISION_INTERVAL}\n")
        f.write(f"# max_green={tc.MAX_GREEN}\n")
        f.write(f"# queue_thresholds={','.join(map(str, tc.QUEUE_THRESHOLDS))}\n")
        f.write(f"# time_thresholds={','.join(map(str, tc.TIME_THRESHOLDS))}\n")
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["phase", "green_queue", "red_queue", "green_time", "q_keep", "q_switch", "visits"])
        for state in sorted(q):
            w.writerow([*state, f"{q[state][tc.KEEP]:.4f}", f"{q[state][tc.SWITCH]:.4f}", visits[state]])


visits = defaultdict(int)


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    root = os.path.dirname(here)
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--config", default=os.path.join(root, "sumofiles", "intersection", "intersection.sumocfg"))
    p.add_argument("--sumo", default=None, help="SUMO binary (default: from PATH or SUMO_HOME)")
    p.add_argument("--episodes", type=int, default=80)
    p.add_argument("--duration", type=int, default=3600)
    p.add_argument("--scale", type=float, default=1.0)
    p.add_argument("--alpha", type=float, default=0.1)
    p.add_argument("--gamma", type=float, default=0.9)
    p.add_argument("--epsilon-start", type=float, default=1.0)
    p.add_argument("--epsilon-end", type=float, default=0.05)
    p.add_argument("--seed", type=int, default=0, help="seed for exploration")
    p.add_argument("--out", default=os.path.join(here, "policy", "qtable.csv"))
    args = p.parse_args()
    args.sumo = find_sumo(args.sumo)
    random.seed(args.seed)

    q = defaultdict(lambda: [0.0, 0.0])
    log_path = os.path.join(os.path.dirname(args.out), "training_log.csv")
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(log_path, "w", newline="", encoding="utf-8") as log_file:
        log = csv.writer(log_file, lineterminator="\n")
        log.writerow(["episode", "sumo_seed", "epsilon", "mean_halting_vehicles", "reward", "states"])
        for episode in range(args.episodes):
            # linear decay over the first 80 % of the episodes
            progress = min(1.0, episode / max(1, 0.8 * (args.episodes - 1)))
            epsilon = args.epsilon_start + (args.epsilon_end - args.epsilon_start) * progress
            start = time.time()
            halting, reward = run_episode(args, q, 1000 + episode, epsilon)
            log.writerow([episode, 1000 + episode, f"{epsilon:.3f}", f"{halting:.2f}", f"{reward:.1f}", len(q)])
            log_file.flush()
            print(f"episode {episode:3d}  eps={epsilon:.2f}  halting={halting:6.2f}  "
                  f"reward={reward:9.1f}  states={len(q):3d}  ({time.time() - start:.1f}s)")
            save_policy(q, args.out)
    print(f"policy written to {args.out}")


if __name__ == "__main__":
    main()
