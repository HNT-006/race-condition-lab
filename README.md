# Race Condition Lab

A Java concurrency experiment that demonstrates race conditions, explains the underlying causes, and compares four counter implementations in terms of correctness and performance.

The project explores how multiple threads interact with shared mutable state and evaluates three synchronization strategies: `synchronized`, `AtomicInteger`, and `LongAdder`.

Several threads increment one shared counter. The expected result is `threads × 10,000,000`. Four implementations of the same `Counter` interface are compared on **correctness** and **speed**.

## Project structure

```
race-condition-lab/
├── .gitignore
└── src/
    ├── Counter.java              // interface: increment(), get()
    ├── UnsafeCounter.java        // plain count++ (no protection)
    ├── SynchronizedCounter.java  // mutual exclusion with synchronized
    ├── AtomicCounter.java        // lock-free, AtomicInteger (CAS)
    ├── AdderCounter.java         // striped counter, LongAdder
    └── Main.java                 // benchmark harness
```

All counters implement `Counter`, so `Main` runs every version through the same code path (polymorphism). Adding a new version only needs one new class.

## How to run

```bash
javac -d out src/*.java
java -cp out Main
```

Run from a terminal rather than an IDE debug session: debug mode disables many JIT optimizations and changes the timings. One pass over all configurations takes roughly 20 seconds.

## Why `count++` is not safe

`count++` looks like one operation, but it is three:

```
1. READ   count from memory into a register
2. ADD    register + 1
3. WRITE  the register back to memory
```

When two threads interleave these steps, an update can be lost (**Lost Update**):

| Step | Thread A | Thread B | count |
|---|---|---|---|
| 1 | READ → 5 | | 5 |
| 2 | | READ → 5 | 5 |
| 3 | ADD → 6, WRITE 6 | | 6 |
| 4 | | ADD → 6, WRITE 6 | **6** (should be 7) |

Two increments happened, but the counter only moved by one. The final result depends on how the OS scheduler interleaves the threads, which is why the bug is non-deterministic.

The bytecode confirms it. Output of `javap -c UnsafeCounter` (Java 25.0.2), `increment()` method:

```
public void increment();
  Code:
     0: aload_0
     1: dup
     2: getfield      #7    // Field count:I     <- READ
     5: iconst_1
     6: iadd                                     <- ADD
     7: putfield      #7    // Field count:I     <- WRITE
    10: return
```

A thread can be preempted between `getfield` and `putfield`. That window is exactly where another thread's update gets overwritten.

## The four implementations

| Version | Strategy | How it works |
|---|---|---|
| `UnsafeCounter` | None | Plain `count++`, shared by all threads |
| `SynchronizedCounter` | Pessimistic | A thread must own the object's lock to enter; others block until it is released |
| `AtomicCounter` | Optimistic | CAS loop: read the value, compute the new one, write only if nobody changed it in between, otherwise retry |
| `AdderCounter` | Optimistic, striped | Updates are spread over several cells so threads rarely touch the same memory location |

## How LongAdder works

`LongAdder` reduces contention by **striping**: instead of one shared variable it keeps a `base` value and an array of `cells`.

1. A thread first tries a CAS on `base`. If there is no conflict, the update lands in `base`.
2. On conflict, a `cells` array is created (initial size 2). Each thread is mapped to a cell by a per-thread hash (the *probe*) and updates that cell with CAS. A thread normally stays on its cell.
3. If a CAS on a cell fails, the thread first retries with a new hash. If collisions persist, the array doubles in size, up to the smallest power of two that is at least the number of logical processors reported by the JVM.
4. `sum()` returns `base + Σ cells`.

Details that matter:

- One flag (`cellsBusy`) guards creating or expanding the array. Normal updates to a cell are plain CAS with no locking. While the flag is held, a thread falls back to adding to `base`.
- Each `Cell` is padded to occupy its own cache line. Without this, neighbouring cells would suffer false sharing and the benefit would disappear.
- Individual cells hold different partial values. Only the total is meaningful.

**The trade-off:** the cost moves from writes to reads. `sum()` has to walk `base` and every cell, and while other threads are still writing it is **not an atomic snapshot**. In this lab `sum()` is called after `join()`, which guarantees that every update made by the finished threads is visible to the main thread, so the total is exact.

## Benchmark

**Method**

- Each thread performs 10,000,000 increments.
- A fresh counter is created for every measurement.
- Time is measured with `System.nanoTime()` around `start()` … `join()`.
- 3 passes in the same session; the mean is reported.
- Run from a terminal (`java Main`).

**Environment**

| | |
|---|---|
| CPU | Intel Core i7-1355U, 1.70 GHz base (10 cores: 2 performance + 8 efficiency, 12 logical threads) |
| RAM | 16 GB |
| OS | Windows |
| Java | 25.0.2 LTS (HotSpot 64-Bit Server VM) |

**Correctness**

`SynchronizedCounter`, `AtomicCounter` and `AdderCounter` produced exactly `threads × 10,000,000` in every measurement. `UnsafeCounter` was wrong in every measurement: it lost between 13% and 49% of the increments, and the amount changed from run to run.

**Time: mean in ms over 3 passes (lower is better)**

| Threads | Unsafe (wrong result) | Synchronized | Atomic | LongAdder |
|---|---|---|---|---|
| 2 | 7 | 1,214 | 222 | 79 |
| 4 | 583 | 3,617 | 663 | 99 |
| 8 | 2,140 | 8,792 | 1,434 | 107 |

**Throughput: million increments per second (higher is better)**

Total work grows with the number of threads, so throughput is the fair way to compare. Unsafe is left out because its result is wrong.

| Threads | Synchronized | Atomic | LongAdder |
|---|---|---|---|
| 2 | 16.5 | 90.0 | 254 |
| 4 | 11.1 | 60.3 | 404 |
| 8 | 9.1 | 55.8 | 745 |

<details>
<summary>Raw measurements (ms), order: Unsafe, Synchronized, Atomic, LongAdder</summary>

| Threads | Pass 1 | Pass 2 | Pass 3 |
|---|---|---|---|
| 2 | 6, 1415, 236, 79 | 7, 895, 229, 79 | 7, 1332, 202, 78 |
| 4 | 637, 4376, 581, 97 | 629, 3520, 728, 102 | 484, 2956, 680, 98 |
| 8 | 1177, 7426, 1308, 105 | 3390, 11819, 1608, 109 | 1852, 7130, 1387, 108 |

Unsafe final values (expected 20,000,000 / 40,000,000 / 80,000,000):

| Threads | Pass 1 | Pass 2 | Pass 3 |
|---|---|---|---|
| 2 | 10,120,259 | 17,334,241 | 12,142,937 |
| 4 | 23,375,207 | 25,846,778 | 27,063,192 |
| 8 | 41,536,467 | 44,680,894 | 41,220,715 |

</details>

<note>Note: These results are specific to the tested hardware, JVM version, and workload. They should be interpreted as observations from this experiment rather than universal performance guarantees. </note>
### Observations

1. **Unsafe is non-deterministic.** The lost amount ranges from 13% to 49%. At 2 threads in pass 1 the final value (10,120,259) is almost exactly one thread's workload (10,000,000), as if one thread's whole run had been overwritten.
2. **Unsafe's speed is not meaningful.** At 2 threads it finishes 20 million increments in 6 to 7 ms, about 0.3 ns each. That is too fast for a load-add-store on shared memory in every iteration, so the JIT most likely kept `count` in a register inside the loop and wrote it back at the end. This is a hypothesis, to be tested in a visibility experiment.
3. **Synchronized is the slowest everywhere and degrades as threads are added.** Cost per increment grows from about 61 ns (2 threads) to 110 ns (8 threads), and throughput falls from 16.5 to 9.1 M/s. It also has the highest run-to-run variance (7,130 to 11,819 ms at 8 threads).
4. **Atomic is 5 to 6 times faster than Synchronized** at every thread count (5.5×, 5.5×, 6.1×). But its throughput also *falls* as threads are added (90 → 60 → 56 M/s): all threads fight for one memory location, so extra threads add retries and cache-line transfers instead of speed.
5. **LongAdder is the only one that scales.** Throughput rises 2.9× from 2 to 8 threads, and four times the work costs only 1.4× the time (79 → 107 ms). At 8 threads it is 13× faster than Atomic and 82× faster than Synchronized. This supports the hypothesis that the bottleneck of the other approaches is contention on a single memory location: removing it lets threads actually run in parallel. The experiment does not separate how much of that contention is CAS retries and how much is cache-line bouncing.

### Methodology note: an earlier result that did not reproduce

A first session with 1,000,000 increments per thread suggested that Atomic's cost per increment rose from 19 to 68 ns at 8 threads, and that its advantage over Synchronized shrank to 1.3×. With 10× more work per thread this did **not** reproduce (about 11 to 18 ns, advantage stayed at 5 to 6×). Those short runs were most likely dominated by thread start-up and JIT warm-up, so conclusions drawn from them were an artifact of the measurement.

Lesson: when the conclusion of a benchmark changes with the workload size, the benchmark is measuring something other than what you think. Numbers from different sessions are also never mixed in one table here.

### Limitations

- Only 3 passes in one session, no explicit warm-up phase and no JMH, so results are indicative rather than statistically rigorous.
- The test machine is a low-power (U-series) hybrid laptop CPU, so timings also vary with thermal/power limits and with which core type (performance or efficiency) the OS picks for each thread.
- One shared variable and a loop that does nothing else is the worst case for contention. Real programs spend most of their time outside the critical section, so real differences are smaller.
- Only the write path is measured. The higher cost of `LongAdder.sum()` is not.

## When to use what

| Situation | Tool |
|---|---|
| One shared number that needs an exact value at any moment, or a check-then-act on it | `AtomicInteger` / `AtomicLong` (`updateAndGet`, `compareAndSet`) |
| Several variables that must stay consistent with each other | `synchronized` or `ReentrantLock` |
| A counter updated very often by many threads and read rarely (metrics, hit counters) | `LongAdder` |
| Need `tryLock`, timeout, interruptible waiting, multiple conditions | `ReentrantLock` |

## Beyond this lab: check-then-act

Each atomic operation is safe, but a **sequence** of two atomic operations is not:

```java
if (counter.get() < 10) {       // atomic
    counter.incrementAndGet();  // atomic, but the pair is NOT atomic
}
```

Two threads can both see `9` and both increment, leaving the counter at 11. The same bug appears with `ConcurrentHashMap` (`containsKey` then `put`). The fix is to make the check and the update **one** atomic operation: `updateAndGet`, `compareAndSet` in a loop, `putIfAbsent`, `merge`, or a lock around both steps.

`LongAdder` cannot express this at all. Its total is *computed* from many cells rather than stored in one place, so there is no single value to compare-and-swap against.

## Next steps

- [x] Add `LongAdder` to the benchmark.
- [ ] Visibility Lab: `volatile`, stop flags, why `volatile count++` is still wrong, and the JIT register hypothesis from observation 2.
- [ ] Deadlock Lab: `ReentrantLock.tryLock()` and lock ordering.
