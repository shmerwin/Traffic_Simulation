# Traffic Simulation – Real-Time SUMO Control with JavaFX

A Java desktop application for controlling and monitoring the [Eclipse SUMO](https://eclipse.dev/sumo/) (Simulation of Urban MObility) engine in real time. It was developed as a team project at the Frankfurt University of Applied Sciences and provides a high-level interface for traffic analysis, adaptive signal control, and dynamic vehicle interaction.

**Tech stack:** Java 21 · JavaFX 21 · SUMO / TraCI (TraaS) · Apache PDFBox · Maven

<!--
  Screenshot / demo placeholder.
  Add a screenshot or GIF of the running application (with SUMO connected) as
  docs/screenshot.png (or docs/demo.gif) and replace this comment with:
  ![Traffic Simulation – Frankfurt network](docs/screenshot.png)
-->

## Team

This was a five-person university team project:

- Sherwin Nourinfar
- David Eslami Amirabadi
- Cagla Aktas
- Ha Cuong Tran
- Huu Van Duc

## My contributions

Sherwin Nourinfar authored about two thirds of the commits. Main areas:

- **Simulation core:** designed and refactored `SimulationController` (vehicle injection with offsets, crash fixes, stress-test mode) and the traffic-light wrapper (phase handling, clickable traffic lights, adaptive logic).
- **Rendering & UI:** performance work on the JavaFX map canvas, statistics and CSV/PDF export with filters, application layout.
- **Build & tooling:** Maven setup including the bundled TraCI library, packaging, structured file logging and custom exceptions, Javadoc.
- **Maps:** prepared and tuned the SUMO networks (Frankfurt, Langen, Offenbach), including junction joining for the Frankfurt case study.

## Core features

- **Real-time TraCI integration** – bi-directional communication with SUMO via the TraCI API for live data extraction and command injection.
- **Adaptive traffic light control** – a control loop that monitors lane occupancy and waiting times to dynamically adjust signal phases and reduce congestion.
- **High-performance map rendering** – a custom JavaFX canvas that renders large networks (e.g. Frankfurt am Main) with smooth zooming and panning.
- **Dynamic vehicle spawning** – inject vehicles with specific types, colors, and speeds, including a "stress test" mode to evaluate network capacity.
- **Performance optimization** – batch processing of TraCI queries keeps the UI responsive even in complex urban scenarios.
- **Data export** – simulation reports in CSV and PDF format, including speed history and travel-time distributions.

## Technical challenges solved

### Thread synchronization

To prevent race conditions between the JavaFX UI thread and the simulation backend, a locking mechanism (`traciLock`) ensures that only one thread communicates with the SUMO server at a time, preventing socket corruption.

### Network scaling (Frankfurt case study)

Simulating a large network like Frankfurt caused significant performance problems. The network topology was optimized (joining junctions within 45 m) and traffic light logic updates were throttled to prevent thread starvation, so the simulation stays interactive under heavy load.

### Dynamic routing

Vehicles are equipped with rerouting devices, allowing them to find alternative paths autonomously when they encounter congestion caused by signal adjustments or high-density traffic injections.

## Strategy comparison

Four traffic light strategies were compared on a single four-arm intersection (`sumofiles/intersection/`,
two lanes per direction). The demand changes over the hour: first east-west is the main road, then traffic is balanced,
then north-south is the main road. Each strategy ran for one simulated hour on the same 10 seeds (1-10), so every strategy
sees exactly the same arrivals. The RL agent was trained on other seeds (1000-1149).

| Strategy | How it decides |
| --- | --- |
| `fixed` | static program from the network: 42 s green, 3 s yellow per direction |
| `actuated` | virtual detectors 30 m before the stop line; green lasts 5-60 s and ends when no vehicle is on a green detector and someone waits on red |
| `adaptive` | the auto mode of the team's GUI: switch after 5 s if cars wait on red and nothing flows on green, after 30 s if both sides have traffic, at the latest after 60 s |
| `rl` | tabular Q-learning, see [`rl/README.md`](rl/README.md): state = phase, queue on green, queue on red, green time; action = keep or switch every 5 s |

### Results (normal demand, 10 seeds)

![Comparison of the strategies](docs/results/comparison.png)

| Strategy | Mean waiting time [s] | Mean travel time [s] | Throughput [veh/h] | Stops per vehicle |
| --- | --- | --- | --- | --- |
| fixed | 46.6 ± 6.3 | 105.3 ± 7.4 | 1937 ± 38 | 2.0 ± 0.3 |
| actuated | **4.0 ± 0.4** | **55.6 ± 0.5** | **1997 ± 44** | **0.5 ± 0.0** |
| adaptive | 43.5 ± 34.3 | 106.6 ± 46.0 | 1926 ± 64 | 2.6 ± 1.7 |
| rl | 5.5 ± 0.4 | 58.1 ± 0.6 | 1996 ± 44 | 0.7 ± 0.0 |

Mean ± standard deviation over the seeds. With 30 % more traffic (`scale=1.3`):

| Strategy | Mean waiting time [s] | Mean travel time [s] | Throughput [veh/h] | Stops per vehicle |
| --- | --- | --- | --- | --- |
| fixed | 88.2 ± 5.6 | 163.2 ± 7.9 | 2415 ± 45 | 3.7 ± 0.2 |
| actuated | 12.7 ± 3.1 | **68.6 ± 4.7** | 2583 ± 54 | **1.0 ± 0.2** |
| adaptive | 122.2 ± 5.6 | 211.7 ± 8.0 | 2186 ± 44 | 6.8 ± 0.3 |
| rl | **12.3 ± 2.8** | 70.2 ± 4.6 | **2585 ± 53** | 1.3 ± 0.2 |

Full tables with 95 % confidence intervals and paired differences: [`comparison.md`](docs/results/comparison.md) and
[`comparison_scale1.3.md`](docs/results/comparison_scale1.3.md); the raw runs are in the CSV files next to them.
The learning curve of the agent is in [`training.png`](docs/results/training.png).

### What this shows

- **RL clearly beats fixed time and the adaptive logic** on every seed (paired comparison), e.g. 41 s less waiting per vehicle than fixed time.
- **RL does not beat the classic actuated control.** At normal demand actuated is better on every seed
  (1.5 s less waiting, 2.4 s less travel time). With 30 % more traffic, which the agent never saw in training,
  the two are on par: the difference in waiting time (-0.4 s) is not significant, and actuated still has fewer stops.
  A well-tuned rule-based controller is a strong baseline on a single isolated intersection. An advantage of RL
  would more likely show in coordinated networks, which this setup does not cover.
- **The team's adaptive logic is unstable.** On average it is close to fixed time but varies a lot between seeds, and under
  heavy traffic it is worse than fixed time with almost 7 stops per vehicle. A likely cause: right after a switch the
  cars on the new green lanes are still standing, so the rule "more than half of the cars on green are halting = jam"
  fires and ends the green again after the 5 s minimum, and the lights keep switching back and forth.
  The rule looks only at halting cars, not at how long the queue has been discharging.
- Limits: one intersection, synthetic demand, one hour per run, a small state space for the agent.

Reproduce:

```bash
./mvnw package -DskipTests
java -jar target/TrafficSimulation-1.0-SNAPSHOT.jar --batch scenarios/comparison.properties
java -jar target/TrafficSimulation-1.0-SNAPSHOT.jar --batch scenarios/comparison.properties scale=1.3 output=docs/results/comparison_scale1.3.csv
python rl/plot_results.py docs/results/comparison.csv --out docs/results
```

## Prerequisites

- **JDK 21** or newer (the project is compiled with `maven.compiler.source/target = 21`).
- **Eclipse SUMO** (1.21.0 or newer recommended; the bundled scenarios were generated with SUMO 1.25.0).
- The SUMO `bin` directory must be on your `PATH` – the application starts the `sumo` binary by name.
- **Maven 3.x** (standalone or the one bundled with your IDE).

## Build & run

```bash
git clone https://github.com/shmerwin/Traffic_Simulation.git
cd Traffic_Simulation

# Build a self-contained ("shaded") jar including JavaFX and all dependencies
mvn package

# Run it from the repository root (the scenario path is relative to it)
java -jar target/TrafficSimulation-1.0-SNAPSHOT.jar
```

Alternatively, import the project as a Maven project in your IDE and run `controller.MainLauncher` with the repository root as the working directory.

In the application:

1. Press **Play** to start SUMO and open the TraCI connection.
2. Use the panels on the right to control traffic lights, spawn vehicles, and view statistics.

> **Note on the TraCI dependency:** the TraCI/TraaS client library is not published on Maven Central. It is shipped in the in-project Maven repository under [`repo/`](repo/) and resolved automatically via the `local-repo` entry in `pom.xml` – no manual `mvn install:install-file` step is needed.

## Project structure

| Path | Contents |
| --- | --- |
| `src/controller/` | Main simulation loop, TraCI connection lifecycle, event handling, report export |
| `src/model/` | Data wrappers for vehicles, traffic lights, and edges, handling state synchronization |
| `src/view/` | JavaFX UI components, including the custom map canvas and dashboard panels |
| `resources/` | UI assets |
| `sumofiles/` | SUMO scenarios (Frankfurt, Langen, Offenbach): networks, routes, and `.sumocfg` configurations |
| `repo/` | In-project Maven repository containing the TraCI client library |
| `docs/` | Screenshots / demo material for this README |

The application loads `sumofiles/frankfurt/frankfurt_city.sumocfg` by default (see `src/controller/Main.java`).
