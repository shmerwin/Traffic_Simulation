Seeds: 1-10 (10 runs per strategy). Mean ± standard deviation, 95 % confidence interval in brackets.

| Strategy | Mean waiting time [s] | Mean travel time [s] | Throughput [veh/h] | Stops per vehicle |
| --- | --- | --- | --- | --- |
| fixed | 46.6 ± 6.3 [42.1, 51.1] | 105.3 ± 7.4 [100.0, 110.6] | 1937.2 ± 37.7 [1910.2, 1964.2] | 2.0 ± 0.3 [1.8, 2.2] |
| actuated | 4.0 ± 0.4 [3.7, 4.3] | 55.6 ± 0.5 [55.3, 56.0] | 1997.0 ± 44.2 [1965.3, 2028.7] | 0.5 ± 0.0 [0.5, 0.5] |
| adaptive | 43.5 ± 34.3 [19.0, 68.0] | 106.6 ± 46.0 [73.7, 139.5] | 1925.5 ± 63.8 [1879.9, 1971.1] | 2.6 ± 1.7 [1.3, 3.8] |
| rl | 5.5 ± 0.4 [5.2, 5.7] | 58.1 ± 0.6 [57.7, 58.5] | 1995.5 ± 44.1 [1963.9, 2027.1] | 0.7 ± 0.0 [0.7, 0.7] |

Paired difference rl - other strategy on the same seeds (negative is better for time and stops, positive for throughput):

| Compared with | Mean waiting time [s] | Mean travel time [s] | Throughput [veh/h] | Stops per vehicle |
| --- | --- | --- | --- | --- |
| fixed | -41.2 [-45.6, -36.7], rl better on 10/10 | -47.2 [-52.5, -41.9], rl better on 10/10 | +58.3 [+49.3, +67.3], rl better on 10/10 | -1.3 [-1.5, -1.1], rl better on 10/10 |
| actuated | +1.5 [+1.3, +1.7], rl better on 0/10 | +2.4 [+2.2, +2.6], rl better on 0/10 | -1.5 [-4.2, +1.2], rl better on 3/10 | +0.2 [+0.2, +0.2], rl better on 0/10 |
| adaptive | -38.0 [-62.7, -13.4], rl better on 10/10 | -48.5 [-81.5, -15.5], rl better on 10/10 | +70.0 [+24.1, +115.9], rl better on 10/10 | -1.9 [-3.1, -0.6], rl better on 10/10 |
