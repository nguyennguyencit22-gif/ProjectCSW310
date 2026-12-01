/**
 * Runs the enabled candidates on one parent block and keeps the fewest regions.
 * Modes (each adds to the previous): multi, merge, layer, full.
 */
final class HybridCompressor implements BlockCompressor {
    private final boolean postMerge, layers, columns;
    private final long deadline;
    private final Block block = new Block();
    private final MultiOrderGreedy greedy = new MultiOrderGreedy();
    private final PostMerge merger = new PostMerge();
    private final Optimal2D optimal = new Optimal2D();
    private final LayerMerge3D layerMerge = new LayerMerge3D();
    private final ColumnMerge3D columnMerge = new ColumnMerge3D();
    private RegionList best = new RegionList(1024);
    private RegionList trial = new RegionList(1024);
    private int[] slice = new int[0];

    HybridCompressor(String mode, long deadline) {
        postMerge = !mode.equals("multi");
        layers = mode.equals("layer") || mode.equals("full");
        columns = mode.equals("full");
        this.deadline = deadline;
    }

    @Override
    public void compress(Model m, int bx, int by, int bz, RegionList out) {
        if (block.load(m, bx, by, bz)) {
            out.add(bx, by, bz, m.PX, m.PY, m.PZ, block.g[0]);
            return;
        }
        if (m.PZ == 1 && layers) {
            solveFlat(m, bx, by, bz, out);
            return;
        }

        best.truncate(0);
        boolean have = false;
        for (int[] order : m.PZ == 1 ? MultiOrderGreedy.ORDERS_2D : MultiOrderGreedy.ORDERS_3D) {
            if (have && System.nanoTime() > deadline) {
                break;
            }
            trial.truncate(0);
            greedy.solve(block, order, trial);
            have = keepIfBetter(have);
        }
        if (m.PZ > 1 && (layers || columns)) {
            try {
                for (int axis = 2; axis >= 0; axis--) {
                    if (block.n[axis] == 1) {
                        continue;
                    }
                    if (layers) {
                        trial.truncate(0);
                        layerMerge.solve(block, axis, deadline, trial);
                        keepIfBetter(true);
                    }
                    if (columns) {
                        trial.truncate(0);
                        columnMerge.solve(block, axis, deadline, trial);
                        keepIfBetter(true);
                    }
                }
            } catch (Optimal2D.Deadline timeUp) {
                // The best complete candidate is still valid.
            }
        }
        for (int i = 0, n = best.size(); i < n; i++) {
            out.addRaw(best.raw(i));
        }
    }

    private boolean keepIfBetter(boolean have) {
        if (postMerge) {
            merger.merge(trial, 0, deadline);
        }
        if (!have || trial.size() < best.size()) {
            RegionList t = best;
            best = trial;
            trial = t;
        }
        return true;
    }

    private void solveFlat(Model m, int bx, int by, int bz, RegionList out) {
        int area = m.PX * m.PY;
        if (slice.length < area) {
            slice = new int[area];
        }
        for (int i = 0; i < area; i++) {
            slice[i] = block.g[i];
        }
        optimal.solve(slice, m.PX, m.PY, deadline);
        for (int r = 0; r < optimal.count; r++) {
            int u = optimal.rects[r * 4], v = optimal.rects[r * 4 + 1];
            out.add(bx + u, by + v, bz, optimal.rects[r * 4 + 2], optimal.rects[r * 4 + 3], 1, slice[v * m.PX + u]);
        }
    }
}
