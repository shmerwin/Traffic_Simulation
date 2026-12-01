Seeds: 1-10 (10 runs per strategy). Mean ± standard deviation, 95 % confidence interval in brackets.

| Strategy | Mean waiting time [s] | Mean travel time [s] | Throughput [veh/h] | Stops per vehicle |
| --- | --- | --- | --- | --- |
| fixed | 88.2 ± 5.6 [84.2, 92.2] | 163.2 ± 7.9 [157.5, 168.8] | 2414.9 ± 44.9 [2382.8, 2447.0] | 3.7 ± 0.2 [3.5, 3.8] |
| actuated | 12.7 ± 3.1 [10.5, 14.9] | 68.6 ± 4.7 [65.3, 71.9] | 2583.1 ± 53.5 [2544.8, 2621.4] | 1.0 ± 0.2 [0.8, 1.1] |
| adaptive | 122.2 ± 5.6 [118.2, 126.2] | 211.7 ± 8.0 [206.0, 217.4] | 2185.9 ± 44.4 [2154.1, 2217.7] | 6.8 ± 0.3 [6.6, 7.1] |
| rl | 12.3 ± 2.8 [10.3, 14.3] | 70.2 ± 4.6 [67.0, 73.5] | 2584.8 ± 53.4 [2546.6, 2623.0] | 1.3 ± 0.2 [1.1, 1.4] |

Paired difference rl - other strategy on the same seeds (negative is better for time and stops, positive for throughput):

| Compared with | Mean waiting time [s] | Mean travel time [s] | Throughput [veh/h] | Stops per vehicle |
| --- | --- | --- | --- | --- |
| fixed | -75.9 [-79.4, -72.4], rl better on 10/10 | -92.9 [-98.3, -87.5], rl better on 10/10 | +169.9 [+157.1, +182.7], rl better on 10/10 | -2.4 [-2.5, -2.2], rl better on 10/10 |
| actuated | -0.4 [-1.5, +0.7], rl better on 6/10 | +1.6 [+0.0, +3.2], rl better on 1/10 | +1.7 [-1.9, +5.3], rl better on 5/10 | +0.3 [+0.2, +0.4], rl better on 0/10 |
| adaptive | -109.9 [-112.4, -107.5], rl better on 10/10 | -141.4 [-144.6, -138.3], rl better on 10/10 | +398.9 [+352.2, +445.6], rl better on 10/10 | -5.6 [-5.7, -5.4], rl better on 10/10 |
