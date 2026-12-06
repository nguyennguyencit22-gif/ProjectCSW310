# Spatial Block Compression - Algorithm Analysis

## 1. Final Algorithm

_Responsible: Dương Tấn Phát (C)._

The program splits the map into independent parent blocks and compresses each block separately. A region can never cross a parent boundary, so the blocks can be optimized independently and the total is the sum of the block results.

For each block, `HybridCompressor` does the following:

1. **Uniform block:** if every cell has the same label, output one region.
2. **2D block (depth 1):** run `Optimal2D`, an exact minimum rectangle partition.
3. **3D block:** generate these candidates and keep the one with the fewest regions:
   - `MultiOrderGreedy`: grow a box from each uncovered cell, trying all 6 axis orders.
   - `LayerMerge3D`: sweep slices along each axis. For each slice, compare (A) a fresh optimal 2D partition, extending boxes it repeats exactly, with (B) extending every box that still fits and optimally partitioning the remainder. Keep the plan that opens fewer new boxes.
   - `ColumnMerge3D`: group columns along each axis by their exact label sequence, partition the class map optimally, then cut each rectangle where its column changes label.
   - `PostMerge`: applied to each candidate, it merges same-label boxes that share a complete face.

`Optimal2D` works on the vertices of the grid. A vertex is concave when exactly three of its four surrounding cells share a label. A vertex where only two diagonal cells share a label is not concave: every region has a convex corner there, so no cut starts from it. Horizontal and vertical chords join pairs of concave vertices through the interior of a region. Crossing chords form a bipartite conflict graph. Hopcroft-Karp finds a maximum matching, and König's theorem turns it into a maximum set of non-crossing chords. Those chords are cut, then every concave vertex that is still unresolved receives one horizontal cut. This is the chord-based method for minimum rectangular partitions described by Ferrari, Sankar and Sklansky and by Lipski and others [2, 3].

**Safety.** The optimizer has a 2.0 s budget measured from the start of `main`. After that, remaining blocks use the plain x, y, z greedy. If an optimizer throws any `Throwable` on a block, that block's partial output is discarded and the block is recomputed by greedy.

## 2. Data Structures

_Responsible: Nguyễn Minh Nguyên (A)._

The structures are built from flat primitive arrays. A map can contain 4,194,304 cells and, in the worst case, the same number of regions, so one Java object per cell or region would add large memory and garbage-collection costs.

| Structure             | Representation                                                   | Purpose                                                    |
| --------------------- | ---------------------------------------------------------------- | ---------------------------------------------------------- |
| `Model`               | `byte[] cell`, `String[] names`, map and parent sizes            | Stores the whole map as label indices                      |
| `Block`               | Local `byte[] g` with axis strides                               | Gives each algorithm a compact copy of one parent block    |
| `RegionList`          | Growable `long[]`, one value per region                          | Stores candidate and final regions                         |
| Coverage arrays       | `boolean[]` with one entry per block cell                        | Records which cells a greedy pass has covered              |
| `Optimal2D` graph     | `byte[]` walls and vertex types, compressed adjacency in `int[]` | Stores cuts, concave vertices and the chord conflict graph |
| `ColumnMerge3D` table | Open-addressing hash table in `int[]`                            | Groups identical columns, confirmed by exact comparison    |
| `PostMerge` keys      | Sorted `long[]`                                                  | Places boxes that can merge next to each other             |

**Map storage.** A cell is stored at `idx = (z * Y + y) * X + x`. There are at most 6 labels, so one byte per cell is enough and the largest map uses about 4 MB. Moving along x reaches the next array element, so the most frequent scans read memory sequentially, which suits the CPU cache.

**Coordinates.** The first row in the input is `y = 0`. This was checked against `tests/0.out`, which is valid only without flipping the y-axis. Slices are read in file order, with the first slice treated as `z = 0`.

**Region storage.** Each region is packed into 63 bits of one `long`:

```text
x:12 | y:12 | z:6 | (w-1):12 | (h-1):12 | (d-1):6 | label:3
```

Coordinates and sizes fit because horizontal dimensions are at most 4,096, depth is at most 64, and sizes are at least 1. Storing `size - 1` lets a size of 4,096 fit in 12 bits. In the worst case the payload is about 34 MB, compared with roughly 200 MB for a separate `int[7]` object per region.

**Block-local work arrays.** Algorithms reuse their work arrays between blocks instead of allocating new ones. Each array is cleared only over the part the current block uses, which keeps the work proportional to the block size and reduces garbage collection.

**Common interface.** Every top-level compressor implements `BlockCompressor.compress(Model, bx, by, bz, RegionList)`. This lets `Main` run the optimizer on one block, discard that block's partial result with `RegionList.truncate` if it fails, and recompute the block with greedy.

## 3. Correctness Reasoning

_Responsible: Dương Tấn Phát (C), with Nguyễn Minh Nguyên (A) for the greedy part._

A valid output must cover each cell exactly once, keep its label, and stay within the model and one parent.

- **Parent and model bounds.** Every algorithm runs on one block and only grows within that block's limits.
- **Greedy.** A box starts at an uncovered cell and grows only over cells that are uncovered and have the same label, so boxes cannot overlap or change a label. The scan visits every cell, so no cell is left uncovered.
- **Optimal2D.** Walls and cuts divide the block into faces, and the extraction step reads one rectangle per face. It verifies that each face is a true rectangle with one label and no inner wall, and throws an exception otherwise, which triggers the greedy fallback.
- **LayerMerge3D.** Plan A uses a complete partition of the slice and extends a box only when one of its rectangles has the same footprint and label. Plan B extends boxes only after checking that their whole footprint has their label, then partitions exactly the remaining cells. In both plans, every cell of the slice belongs to one extended or one new box.
- **ColumnMerge3D.** Columns in one class are compared exactly, not only by hash. All columns of a rectangle are therefore identical, so each label run is a valid box.
- **PostMerge.** Two boxes merge only when they have the same label and the same cross-section and are adjacent. Their union is a box covering exactly the same cells.
- **Best-of selection.** Each candidate is a complete valid partition of the block, so selecting any one of them is valid.

**Empirical verification.** The independent `Validator` accepts all 16 public outputs. `Fuzz` passed two runs of 2,000 random maps each (seeds 311 and 999), 4,000 maps in total: every output was valid and never used more regions than greedy. On the 1,105 small 2D maps with a single parent (558 and 547 in the two runs), the region count equaled an exhaustive branch-and-bound minimum.

## 4. Time Complexity

_Responsible: Dương Tấn Phát (C)._

Let `N` be the number of cells, `A` the largest slice area of a block, and `R` the number of regions in a candidate.

| Step                      | Time                                                                                                                                                                                                      |
| ------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Read input, write output  | O(N + R)                                                                                                                                                                                                  |
| Greedy, one axis order    | O(N): a failed growth check scans at most the face of the box being grown, which is charged to that box                                                                                                   |
| `Optimal2D` on area `A`   | O(A^1.5) worst case: the graph has O(A) edges because each grid vertex lies on at most one chord per direction, and Hopcroft-Karp, which augments only along shortest paths in each phase, runs in O(E√V) |
| `LayerMerge3D`, one axis  | O(N√A): at most two `Optimal2D` calls per slice                                                                                                                                                           |
| `ColumnMerge3D`, one axis | O(N) expected for hashing, plus one `Optimal2D` call                                                                                                                                                      |
| `PostMerge`, one pass     | O(R log R)                                                                                                                                                                                                |

The 2.0 s budget is checked between steps, not inside them. A step already running, such as one greedy order, one `PostMerge` axis pass or one Hopcroft-Karp phase, therefore finishes after the deadline. Blocks that have not started then use linear greedy. This is why the slowest stress maps take about 2.4 s rather than exactly 2.0 s. The budget is a practical safeguard, not a strict real-time guarantee.

## 5. Space Complexity

_Responsible: Nguyễn Minh Nguyên (A) and Dương Tấn Phát (C)._

The total space is O(N + R). The map uses one byte per cell (about 4 MB at the limit). The program is single-threaded, and its coverage, wall, vertex and graph arrays are O(block size) and reused between blocks. Each region uses 8 bytes in a `RegionList`, so the worst case of 4,194,304 regions needs about 34 MB per list, and the program keeps the output list and up to two candidate lists. `PostMerge` also needs one `long` key per region in the candidate being merged. The largest checkerboard and random maps ran successfully with `-Xmx256m`.

## 6. 2D to 3D Design

_Responsible: Dương Tấn Phát (C)._

The 2D problem has a polynomial exact solution through bipartite matching [2, 3]. The corresponding 3D rectangular partition problem is NP-complete [1], so the program does not attempt an exact 3D solution.

The design reuses the exact 2D solver inside 3D heuristics. `LayerMerge3D` applies it to slices, and `ColumnMerge3D` applies it to a map of column classes. Each runs along all three axes because a model may be coherent along any one of them. The hidden ranking weights 3D at 0.70, which justifies spending most of the optimizer's time on 3D.

## 7. Alternative Approaches Considered

_Responsible: Dương Tấn Phát (C), using the version table from Nguyễn Hoàng Anh Khoa (B)._

Each version adds to the one before it. Results cover public tests 2 to 17, using the median of 3 runs per test. The score is `0.30 × ratio2D + 0.70 × ratio3D`, where lower is better.

| Version                             | 2D regions | 3D regions |    Score | Total time (ms) | Decision                                               |
| ----------------------------------- | ---------: | ---------: | -------: | --------------: | ------------------------------------------------------ |
| `greedy` (x, y, z)                  |    350,293 |     35,599 | 0.042266 |           1,789 | Kept as the fallback                                   |
| `multi` (all axis orders)           |    350,293 |     35,269 | 0.042092 |           2,008 | Kept: small 3D gain                                    |
| `merge` (+ PostMerge)               |    350,293 |     35,269 | 0.042092 |           2,256 | Kept as a cheap safeguard, but no gain on public tests |
| `layer` (+ Optimal2D, LayerMerge3D) |    346,244 |     31,712 | 0.039945 |           2,365 | Kept: the main improvement                             |
| `full` (+ ColumnMerge3D)            |    346,244 |     31,711 | 0.039944 |           2,433 | Final, although the public gain is only 1 region       |

Compared with `greedy`, the final version reduces 2D regions by 1.16% and 3D regions by 10.92%.

## 8. Public Benchmark Results

_Responsible: Nguyễn Hoàng Anh Khoa (B), with Dương Tấn Phát (C) for the baseline explanation._

Environment: Windows 11, Temurin OpenJDK 25.0.4.1. Each runtime is the median of 5 real `java Main` processes, including JVM startup and I/O. Every output was checked by `Validator`.

| Test  | Dim |     Cells | Regions |    Ratio | Time (ms) | Correct |
| ----- | --- | --------: | ------: | -------: | --------: | ------- |
| 2.in  | 2D  |        16 |       9 | 0.562500 |        87 | Yes     |
| 3.in  | 2D  |       384 |      18 | 0.046875 |        85 | Yes     |
| 4.in  | 2D  |       512 |      18 | 0.035156 |        88 | Yes     |
| 5.in  | 2D  |     3,072 |     294 | 0.095703 |        89 | Yes     |
| 6.in  | 2D  |     4,096 |     272 | 0.066406 |        88 | Yes     |
| 7.in  | 2D  |   262,144 |  37,129 | 0.141636 |       169 | Yes     |
| 8.in  | 2D  | 4,194,304 | 307,876 | 0.073403 |       537 | Yes     |
| 9.in  | 2D  |     8,640 |     628 | 0.072685 |        90 | Yes     |
| 10.in | 3D  |         8 |       5 | 0.625000 |        87 | Yes     |
| 11.in | 3D  |       768 |       8 | 0.010417 |        90 | Yes     |
| 12.in | 3D  |       768 |      32 | 0.041667 |        88 | Yes     |
| 13.in | 3D  |       768 |      14 | 0.018229 |        89 | Yes     |
| 14.in | 3D  |     2,048 |      18 | 0.008789 |        93 | Yes     |
| 15.in | 3D  |    12,288 |     991 | 0.080648 |       109 | Yes     |
| 16.in | 3D  |   262,144 |   8,682 | 0.033119 |       256 | Yes     |
| 17.in | 3D  | 1,048,576 |  21,961 | 0.020944 |       414 | Yes     |

Summary: 16 of 16 passed, 2D ratio 0.077405, 3D ratio 0.023890, compression score 0.039944.

**Comparison with BaselineBasicCompression.**

| Test  | Baseline | Ours |
| ----- | -------: | ---: |
| 2.in  |       11 |    9 |
| 10.in |        6 |    5 |
| 13.in |       14 |   14 |

**Explaining the difference on 2.in.** The map, listed from `y = 0` upward, is:

```text
y=0  B B A B
y=1  A A A A
y=2  B A B B
y=3  A A A B
```

Our plain greedy also produces 11 regions. It grows `2,0,1,2,sea` upward, which splits the full sea row `y = 1` into `0,1,2,1`, the cell inside that box, and `3,1,1,1`. Likewise, `1,2,1,2,sea` splits row `y = 3`.

`Optimal2D` instead selects `0,1,4,1,sea` with `2,0,1,1,sea`, and `0,3,3,1,sea` with `1,2,1,1,sea`. Each of the two areas drops from 3 sea regions to 2, so the total drops from 11 to 9.

**Stress tests.** `TestGenerator` produces 18 edge and maximum-size maps, and all pass. The slowest were the worst-case 3D maps: `max3d_checker` at 2,357 ms and `max3d_random_whole` at 2,267 ms (median of 3 runs).

**Validator and failure checks.** The validator rejected all 9 deliberately corrupted outputs: deleted line, duplicated line, wrong label, unknown label, outside the model, parent crossing, zero size, negative value and wrong field count. A negative value is rejected while parsing, so it is reported as a field-format error rather than as a negative coordinate. Injecting a `StackOverflowError` into the optimizer on 3.in, 8.in, 14.in and 17.in, and forcing a 20 ms budget on 8.in and 17.in, still produced valid outputs through the fallback.

## 9. Compression vs Speed Trade-off

_Responsible: Nguyễn Hoàng Anh Khoa (B) and Dương Tấn Phát (C)._

Speed and compression are ranked separately on the hidden suite, while one timeout loses all performance points. The time budget is therefore treated as a safety limit first.

With the original 3.5 s budget, worst-case 3D stress maps took up to 4,207 ms, too close to the 5 s limit. Reducing the budget to 2.0 s and stopping `PostMerge` at the deadline lowered the slowest stress map to about 2.4 s. Total 3D regions across the stress suite rose only from 10,114,172 to 10,115,857 (0.017%), and public results did not change.
On public tests, moving from `greedy` to `full` costs about 640 ms in total across 16 tests and improves the compression score by 5.5%. Every public test has a median runtime under 600 ms.

## 10. AI Usage and Verification

_Responsible: Nguyễn Hoàng Anh Khoa (B) collects this section, and each member adds their own lines._

Claude (Anthropic) was used through Claude Code to analyze the task, draft the Java sources, and draft this report. The group divided the work into three roles, A, B and C, using a role plan drafted with Claude on the web (claude.ai). The member named under each section is responsible for checking that section and the code behind it, and for answering questions about it.

Claude Code also wrote and ran the validator, the fuzz tests and the benchmarks. The validator does not share the compressor's parsing code, but because the same AI wrote both, they can share a wrong assumption. One example is slice order: both treat the first slice as `z = 0`, and the supplied examples do not confirm this because the two slices in `1.in` are identical.

The suggestions were checked by running the code:

- A validator with separate parsing code, tested against 9 deliberately corrupted outputs.
- Randomized fuzz testing, including comparison with an exhaustive minimum on small 2D maps.
- Maximum-size stress tests, a low-memory run, and injected failures in the optimizer.
- Measured version comparisons. These exposed a real problem, a worst-case runtime of about 4.2 s, which led to the reduced time budget.

Individual use and checks:

- **Nguyễn Minh Nguyên (A):** I used Claude Code to analyze the task and to write the input reader, the `Model`, the greedy compressor and `Main`. I ran greedy and the final version on `2.in` (11 and 9 regions, both accepted by the Validator), deleted one output line to confirm that the Validator reports the uncovered cell, ran the largest public map `8.in` (4,194,304 cells) in about 0.8 s (Validator OK, 307,876 regions), and confirmed that the sources total 71,673 bytes with no package declarations.

- **Nguyễn Hoàng Anh Khoa (B):** I used Claude Code to write the Validator, Fuzz, TestGenerator and Benchmark. I then re-ran everything myself on my machine. I compiled with Java 25 and ran Main on 2.in, and the Validator reported OK (regions=9). I changed one sea to land in 2.out, and the Validator reported FAIL (wrong label). I ran Fuzz 2000 311 and got OK (exact2D=558). I ran the Benchmark on the 16 public tests, and all passed (failed=0, compression score 0.039944). The Validator and the test generator were written by the same AI, so they could still share a wrong assumption, for example the order of the z layers.

- **Dương Tấn Phát (C):** I used AI to help me with the code, the theory, and the writing for this task. I did not accept its output without checks. I checked the claims in the theory, such as the NP-hard result for 3D, against real sources. I also traced the algorithm by hand on a small grid, so I can explain it myself.

## 11. Conclusion

_Responsible: Dương Tấn Phát (C)._

The final solution computes an exact minimum partition for 2D parent blocks when it finishes within the time budget, and selects the best of several heuristics for 3D blocks, where the exact problem is NP-complete. It passes all 16 public tests, with a slowest median public runtime under 600 ms and a slowest stress runtime of about 2.4 s on the test machine.

Its main limitation is that 3D results are not guaranteed to be minimal. With more time, the most promising improvement is a search that re-optimizes groups of neighboring boxes in 3D.

## References

1. V. J. Dielissen and A. Kaldewaij, "Rectangular partition is polynomial in two dimensions but NP-complete in three," _Information Processing Letters_, vol. 38, no. 1, pp. 1-6, 1991. doi:10.1016/0020-0190(91)90207-X.
2. L. Ferrari, P. V. Sankar and J. Sklansky, "Minimal rectangular partitions of digitized blobs," _Computer Vision, Graphics, and Image Processing_, vol. 28, no. 1, pp. 58-71, 1984.
3. D. Eppstein, "Graph-Theoretic Solutions to Computational Geometry Problems," 2009. arXiv:0908.3916.
