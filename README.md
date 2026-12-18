# TraceFold

**Which methods took a bigger share of execution samples after a change?**

Compare two Java Flight Recorder files locally. TraceFold reads one event at a time, normalizes each recording separately and sorts methods by absolute percentage-point change. It uses only JDK APIs.

## Reproduce a hot loop change

Use a full JDK 21 with JFR. Run in a scratch checkout. The demo writes or replaces two local files named `rotate.jfr` and `multiply.jfr`.

```sh
java Workload.java
java TraceFold.java rotate.jfr multiply.jfr 5
java TraceFold.java rotate.jfr multiply.jfr 2 --csv > changes.csv
```

Example from one OpenJDK 21 run with 505 and 532 usable samples. Timing and results vary by host and JVM.

| Method | Before | After | Change (pp) |
| --- | ---: | ---: | ---: |
| Workload#rotate(J)J | 100.00% | 0.00% | −100.00 |
| Workload#multiply(J)J | 0.00% | 97.18% | +97.18 |
| Workload#capture(Ljava/lang/String;Z)V | 0.00% | 2.63% | +2.63 |

The workload intentionally switches algorithms. This demonstrates attribution. A larger share alone says nothing about total elapsed time.

## Use your own recordings

```sh
java TraceFold.java before.jfr after.jfr 15 --csv
```

Match traffic, warm-up, JVM settings and recording configuration. Enable **jdk.ExecutionSample** with stack traces. Use repeated runs and compare throughput separately. Sample counts go to stderr. Invalid input or a recording without usable samples returns exit code 2.

## What gets counted

1. Stream each file with RecordingFile and skip unrelated events.
2. Take the first Java frame of each usable execution sample. Group by class, method and JVM descriptor so overloads stay distinct.
3. Compare the union of methods. Missing methods receive zero share. Break equal absolute changes by method name.

This is a sampled leaf-frame view. It omits native-only samples and does not estimate wall time, allocations or inclusive call-tree cost. Identically named classes across class loaders are combined. For M unique methods the aggregation uses O(M) counters and sorting costs O(M log M).

## Verify or contribute

Run `java TraceFold.java --test` for deterministic checks. Run the workload above for an integration check. A useful issue includes the JDK version, relevant recording settings and a synthetic reproducer. Keep real recordings private because they can contain sensitive application data.
