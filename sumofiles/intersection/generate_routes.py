"""Writes intersection.rou.xml: random flows over one hour with a changing main direction.

0-20 min: east-west is the main road, 20-40 min: balanced, 40-60 min: north-south is the main road.
Flows use 'probability' (vehicles per second), so the actual arrivals depend on SUMO's --seed.
"""

HEAVY, MEDIUM, LIGHT = 0.25, 0.12, 0.05
PERIODS = [
    (0, 1200, {"E": HEAVY, "W": HEAVY, "N": LIGHT, "S": LIGHT}),
    (1200, 2400, {"E": MEDIUM, "W": MEDIUM, "N": MEDIUM, "S": MEDIUM}),
    (2400, 3600, {"E": LIGHT, "W": LIGHT, "N": HEAVY, "S": HEAVY}),
]
# destination when coming from an approach: straight, right, left
TURNS = {
    "N": {"S": 0.7, "W": 0.15, "E": 0.15},
    "S": {"N": 0.7, "E": 0.15, "W": 0.15},
    "E": {"W": 0.7, "N": 0.15, "S": 0.15},
    "W": {"E": 0.7, "S": 0.15, "N": 0.15},
}


def main():
    lines = ['<routes>',
             '    <vType id="car" accel="2.6" decel="4.5" sigma="0.5" length="5" minGap="2.5" maxSpeed="13.89"/>']
    for i, (begin, end, demand) in enumerate(PERIODS):
        for origin, rate in demand.items():
            for dest, share in TURNS[origin].items():
                lines.append(f'    <flow id="p{i}_{origin}{dest}" type="car" begin="{begin}" end="{end}" '
                             f'from="{origin}2C" to="C2{dest}" probability="{rate * share:.4f}" '
                             f'departLane="best" departSpeed="max"/>')
    lines.append('</routes>')
    with open("intersection.rou.xml", "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    main()
