"""Summarises a comparison run of the Java batch mode.

    python rl/plot_results.py results/comparison.csv --out docs/results

writes
  <name>.md       table with mean, standard deviation and 95 % confidence interval per strategy,
                  plus paired differences of "rl" against every other strategy (same seeds)
  <name>.png      one panel per key figure, bars = mean, whiskers = 95 % CI, dots = single seeds
  training.png    learning curve from rl/policy/training_log.csv (if present)
"""

import argparse
import csv
import math
import os
import statistics
import sys
from collections import defaultdict

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

ORDER = ["fixed", "actuated", "adaptive", "rl"]
# categorical slots in fixed order (blue, orange, aqua, yellow)
COLORS = {"fixed": "#2a78d6", "actuated": "#eb6834", "adaptive": "#1baf7a", "rl": "#eda100"}
METRICS = [
    ("mean_waiting_time_s", "Mean waiting time [s]", "lower"),
    ("mean_travel_time_s", "Mean travel time [s]", "lower"),
    ("throughput_veh_per_h", "Throughput [veh/h]", "higher"),
    ("mean_stops", "Stops per vehicle", "lower"),
]
TEXT = "#0b0b0b"
MUTED = "#52514e"
GRID = "#e4e3df"

# two-sided 95 % t quantiles for small samples (df = n - 1)
T95 = {1: 12.706, 2: 4.303, 3: 3.182, 4: 2.776, 5: 2.571, 6: 2.447, 7: 2.365, 8: 2.306, 9: 2.262,
       10: 2.228, 11: 2.201, 12: 2.179, 14: 2.145, 19: 2.093, 29: 2.045}


def t95(n):
    df = n - 1
    if df <= 0:
        return float("nan")
    keys = sorted(k for k in T95 if k <= df)
    return T95[keys[-1]] if df < 30 else 1.96


def read(path):
    with open(path, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    data = defaultdict(dict)  # strategy -> seed -> row
    for r in rows:
        data[r["strategy"]][int(r["seed"])] = {k: float(r[k]) for k, _, _ in METRICS}
    return data


def summary(values):
    n = len(values)
    mean = statistics.fmean(values)
    sd = statistics.stdev(values) if n > 1 else 0.0
    half = t95(n) * sd / math.sqrt(n) if n > 1 else 0.0
    return mean, sd, half


def write_table(data, strategies, path):
    seeds = sorted(set.intersection(*(set(data[s]) for s in strategies)))
    lines = [f"Seeds: {seeds[0]}-{seeds[-1]} ({len(seeds)} runs per strategy). "
             "Mean ± standard deviation, 95 % confidence interval in brackets.", ""]
    header = "| Strategy | " + " | ".join(label for _, label, _ in METRICS) + " |"
    lines += [header, "|" + " --- |" * (len(METRICS) + 1)]
    for s in strategies:
        cells = []
        for key, _, _ in METRICS:
            mean, sd, half = summary([data[s][seed][key] for seed in seeds])
            cells.append(f"{mean:.1f} ± {sd:.1f} [{mean - half:.1f}, {mean + half:.1f}]")
        lines.append(f"| {s} | " + " | ".join(cells) + " |")

    if "rl" in strategies:
        lines += ["", "Paired difference rl - other strategy on the same seeds "
                      "(negative is better for time and stops, positive for throughput):", ""]
        lines += ["| Compared with | " + " | ".join(label for _, label, _ in METRICS) + " |",
                  "|" + " --- |" * (len(METRICS) + 1)]
        for other in strategies:
            if other == "rl":
                continue
            cells = []
            for key, _, better in METRICS:
                diffs = [data["rl"][seed][key] - data[other][seed][key] for seed in seeds]
                mean, _, half = summary(diffs)
                wins = sum(1 for d in diffs if (d < 0 if better == "lower" else d > 0))
                cells.append(f"{mean:+.1f} [{mean - half:+.1f}, {mean + half:+.1f}], rl better on {wins}/{len(seeds)}")
            lines.append(f"| {other} | " + " | ".join(cells) + " |")

    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    return seeds


def style(ax):
    for side in ("top", "right"):
        ax.spines[side].set_visible(False)
    for side in ("left", "bottom"):
        ax.spines[side].set_color(GRID)
    ax.tick_params(colors=MUTED, labelsize=9)
    ax.yaxis.grid(True, color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)


def plot_comparison(data, strategies, seeds, path, title):
    fig, axes = plt.subplots(1, len(METRICS), figsize=(13, 3.8))
    for ax, (key, label, better) in zip(axes, METRICS):
        style(ax)
        for i, s in enumerate(strategies):
            values = [data[s][seed][key] for seed in seeds]
            mean, _, half = summary(values)
            ax.bar(i, mean, width=0.6, color=COLORS.get(s, "#888888"), edgecolor="white", linewidth=2, zorder=2)
            ax.errorbar(i, mean, yerr=half, color=TEXT, capsize=4, linewidth=1.2, zorder=3)
            jitter = [(j - (len(values) - 1) / 2) * 0.03 for j in range(len(values))]
            ax.scatter([i + x for x in jitter], values, s=10, color=TEXT, alpha=0.45, zorder=4, linewidths=0)
        ax.set_xticks(range(len(strategies)), strategies, color=TEXT)
        ax.set_ylim(bottom=0)
        ax.set_title(f"{label}\n({better} is better)", fontsize=10, color=TEXT, loc="left")
    fig.suptitle(title, fontsize=12, color=TEXT, x=0.01, ha="left")
    fig.tight_layout()
    fig.savefig(path, dpi=150, facecolor="white")
    plt.close(fig)


def plot_training(log_path, path):
    with open(log_path, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    episodes = [int(r["episode"]) for r in rows]
    halting = [float(r["mean_halting_vehicles"]) for r in rows]
    window = 10
    rolling = [statistics.fmean(halting[max(0, i - window + 1):i + 1]) for i in range(len(halting))]

    fig, ax = plt.subplots(figsize=(8, 3.6))
    style(ax)
    ax.plot(episodes, halting, color="#2a78d6", alpha=0.3, linewidth=1, label="per episode")
    ax.plot(episodes, rolling, color="#2a78d6", linewidth=2, label=f"mean of last {window}")
    ax.set_xlabel("Episode (one simulated hour, new seed each)", color=MUTED, fontsize=9)
    ax.set_ylabel("Mean halting vehicles", color=MUTED, fontsize=9)
    ax.set_ylim(bottom=0)
    ax.set_title("Q-learning training on the intersection (exploration decreases over the episodes)",
                 fontsize=10, color=TEXT, loc="left")
    ax.legend(frameon=False, fontsize=9, labelcolor=TEXT)
    fig.tight_layout()
    fig.savefig(path, dpi=150, facecolor="white")
    plt.close(fig)


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    here = os.path.dirname(os.path.abspath(__file__))
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("results", help="CSV written by the Java batch mode")
    p.add_argument("--out", default="docs/results")
    p.add_argument("--title", default="Traffic light strategies on the single intersection")
    p.add_argument("--name", default="comparison", help="file name prefix for the table and the plot")
    p.add_argument("--training-log", default=os.path.join(here, "policy", "training_log.csv"))
    args = p.parse_args()

    data = read(args.results)
    strategies = [s for s in ORDER if s in data] + sorted(s for s in data if s not in ORDER)
    os.makedirs(args.out, exist_ok=True)
    table = os.path.join(args.out, args.name + ".md")
    seeds = write_table(data, strategies, table)
    plot_comparison(data, strategies, seeds, os.path.join(args.out, args.name + ".png"), args.title)
    if os.path.exists(args.training_log):
        plot_training(args.training_log, os.path.join(args.out, "training.png"))
    print(open(table, encoding="utf-8").read())


if __name__ == "__main__":
    main()
