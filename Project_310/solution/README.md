# Spatial Block Compression

CSW310 - Analysis and Design of Algorithms

Group ID: 2231200100 (the smallest student ID in the group)

## Group members

| Member | Student ID | Responsibility |
|---|---|---|
| Nguyễn Minh Nguyên | 2231209001 | A - core program, input and output |
| Nguyễn Hoàng Anh Khoa | 2231200100 | B - validator, tests and benchmark |
| Dương Tấn Phát | 2231200138 | C - optimization algorithms and analysis |

## Requirements

- JDK 8 or newer. The sources compile with `--release 8` and were tested on Temurin OpenJDK 25.0.4.1.
- Java standard library only.
- No configuration, environment variables or JVM flags are required.

## Build

Run from the `solution/` folder:

```bash
javac *.java
```

## Run the compressor

The compressor reads one map from standard input and writes region records to standard output:

```bash
java Main < ../tests/2.in > 2.out
```

On Windows, use Git Bash or Command Prompt. Windows PowerShell 5.1 does not support `<`, and its `>` writes UTF-16, which corrupts the output file.

## Run the validator

```bash
java Validator ../tests/2.in 2.out
```

It prints `OK` or `FAIL` with the first error, followed by the region count, cell count and compression ratio. The exit code is 0 for a valid output and 1 for an invalid one.

## Other tools

Benchmark the public tests `2.in` to `17.in`, using 3 runs per test, and save a CSV:

```bash
java Benchmark ../tests 3 full results.csv public
```

Run randomized checks with a case count and seed:

```bash
java Fuzz 2000 311
```

Generate the edge-case and maximum-size test suite (about 53 MB), then benchmark it:

```bash
java TestGenerator suite generated
java Benchmark generated 3 full generated.csv
```

Generate one map:

```bash
java TestGenerator <type> X Y Z PX PY PZ labels seed <file>
```

The available types are `uniform`, `checker`, `random`, `blobs` and `layered`.

## Algorithm versions

`java Main` uses the final algorithm, `full`. For experiments, a version can be passed as an argument:

```bash
java Main greedy < ../tests/2.in > 2_greedy.out
```

The available versions are `greedy`, `multi`, `merge`, `layer` and `full`.

## Files

| File | Purpose |
|---|---|
| `Main.java` | Entry point, block loop, time budget and fallback |
| `Model.java`, `Block.java`, `RegionList.java` | Shared data structures |
| `ScannerReader.java`, `RegionWriter.java` | Input reading with `Scanner`, buffered output |
| `BlockCompressor.java` | Common compressor interface |
| `GreedyCompressor.java` | Baseline greedy and safety fallback |
| `HybridCompressor.java` | Selects the best candidate for each block |
| `Optimal2D.java` | Exact minimum 2D rectangle partition |
| `MultiOrderGreedy.java` | Greedy with all axis orders |
| `LayerMerge3D.java`, `ColumnMerge3D.java` | 3D candidates |
| `PostMerge.java` | Merges boxes that share a complete face |
| `Validator.java`, `TestGenerator.java`, `Benchmark.java`, `Fuzz.java` | Verification tools |
| `analysis.md` | Algorithm analysis and results |
