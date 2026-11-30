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
