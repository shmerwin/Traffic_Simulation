# Reinforcement learning for the traffic lights

A small, explainable RL setup: **tabular Q-learning**, trained in Python against SUMO via TraCI,
executed in the Java batch mode as the strategy `rl`. No neural network, the whole policy is a CSV
table that can be read by hand.

## How it fits together

```
rl/train_qlearning.py  --(trains on seeds 1000+)-->  rl/policy/qtable.csv
                                                            |
Java batch mode: strategy "rl" (strategy.QLearningStrategy) loads it and plays greedily
```

The control rules exist twice, in `rl/tls_control.py` and in the Java classes
`strategy.PhaseTracker`, `strategy.ControlledLanes` and `strategy.QLearningPolicy`, and have to stay identical:

| | |
| --- | --- |
| **decision** | during green, first after 5 s, then every 5 s: *keep green* or *switch* |
| **switch** | go to the next phase (yellow); SUMO runs yellow normally, then the next green starts |
| **safety** | green always ends after 90 s |
| **state** | (phase index, halting vehicles on green lanes, halting vehicles on red lanes, seconds of green), counts bucketed as 0 / 1-3 / 4-7 / 8-14 / 15+, time as <10 / <20 / <30 / <45 / 45+ |
| **reward** | minus the halting vehicles on all incoming lanes, summed over the steps between two decisions, divided by 10 |
| **learning** | Q-learning, alpha 0.1, gamma 0.9, epsilon-greedy from 1.0 down to 0.05 |
| **unknown state / tie** | keep green |

All traffic lights share one table, so the policy can also be run on bigger maps, but it was only trained
on the single intersection in `sumofiles/intersection/`.

## Train

```bash
python -m venv .venv
.venv/Scripts/pip install -r rl/requirements.txt      # Windows; Linux/macOS: .venv/bin/pip
.venv/Scripts/python rl/train_qlearning.py --episodes 150
# if sumo is not on the PATH: --sumo "C:/Program Files (x86)/SUMO/bin/sumo.exe"
```

One episode is one simulated hour (about 5 s on a laptop). The script writes

- `rl/policy/qtable.csv` – the policy
- `rl/policy/training_log.csv` – mean number of halting vehicles and reward per episode

Training seeds start at 1000, the comparison uses seeds 1-10, so the evaluation traffic was never seen in training.

## Use the policy

```bash
java -jar target/TrafficSimulation-1.0-SNAPSHOT.jar --batch scenarios/intersection.properties strategies=fixed,actuated,adaptive,rl
# another table: rl.policy=path/to/qtable.csv
```

`python rl/plot_results.py docs/results/comparison.csv --out docs/results` turns a result CSV into the
comparison table and plot used in the main README, plus the learning curve from `training_log.csv`.

## Tests

`python -m unittest discover rl` checks the shared constants and helpers on the Python side;
the Java side is covered by `test/strategy/`.
