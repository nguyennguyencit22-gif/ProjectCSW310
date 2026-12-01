import java.util.Arrays;

/**
 * Sweeps slices along one axis. For each slice it compares two plans and keeps the one that
 * opens fewer new boxes: (A) a fresh optimal 2D partition, extending boxes it repeats exactly,
 * or (B) extending every box that still fits, then optimally partitioning the remainder.
 */
final class LayerMerge3D {
    private final Optimal2D fresh = new Optimal2D();
    private final Optimal2D rest = new Optimal2D();
    private int[] slice = new int[0], masked = new int[0], cornerOf = new int[0];
    private int[] bu = new int[64], bv = new int[64], bdu = new int[64], bdv = new int[64];
    private int[] bl = new int[64], bw = new int[64], next = new int[64];
    private boolean[] keep = new boolean[64];
    private int active;

    void solve(Block b, int axis, long deadline, RegionList out) {
        final int au = axis == 0 ? 1 : 0, av = axis == 2 ? 1 : 2;
        final int U = b.n[au], V = b.n[av], W = b.n[axis], area = U * V;
        final int su = b.s[au], sv = b.s[av], sw = b.s[axis];
        if (slice.length < area) {
            slice = new int[area];
            masked = new int[area];
            cornerOf = new int[area];
        }
        active = 0;
        for (int w = 0; w < W; w++) {
            if (System.nanoTime() > deadline) {
                throw new Optimal2D.Deadline();
            }
            for (int v = 0, k = 0; v < V; v++) {
                int i = w * sw + v * sv;
                for (int u = 0; u < U; u++, i += su) {
                    slice[k++] = b.g[i];
                }
            }
            fresh.solve(slice, U, V, deadline);
            int planA = countNewFresh(U, area);

            System.arraycopy(slice, 0, masked, 0, area);
            int kept = 0;
            for (int t = 0; t < active; t++) {
                keep[t] = fits(t, U);
                if (keep[t]) {
                    kept++;
                    for (int y = bv[t]; y < bv[t] + bdv[t]; y++) {
                        Arrays.fill(masked, y * U + bu[t], y * U + bu[t] + bdu[t], -1);
                    }
                }
            }
            int planB = Integer.MAX_VALUE;
            if (kept > 0) {
                rest.solve(masked, U, V, deadline);
                planB = rest.count;
            }

            if (planB <= planA) {
                closeUnkept(b, au, av, axis, w, out);
                openAll(rest, slice, U, w);
            } else {
                countNewFresh(U, area); // refresh keep[] for plan A
                closeUnkept(b, au, av, axis, w, out);
                openUnmatched(U, w);
            }
        }
        for (int t = 0; t < active; t++) {
            b.emit(out, au, av, axis, bu[t], bv[t], bw[t], bdu[t], bdv[t], W - bw[t], bl[t]);
        }
    }

    private boolean fits(int t, int U) {
        int label = bl[t];
        for (int y = bv[t]; y < bv[t] + bdv[t]; y++) {
            int from = y * U + bu[t];
            for (int i = from; i < from + bdu[t]; i++) {
                if (slice[i] != label) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Marks active boxes repeated exactly by the fresh partition and returns its new-box count. */
    private int countNewFresh(int U, int area) {
        Arrays.fill(cornerOf, 0, area, -1);
        if (keep.length < active + 1) {
            keep = new boolean[active * 2 + 1];
        }
        for (int t = 0; t < active; t++) {
            cornerOf[bv[t] * U + bu[t]] = t;
            keep[t] = false;
        }
        int fresh2 = 0;
        for (int r = 0; r < fresh.count; r++) {
            int u = fresh.rects[r * 4], v = fresh.rects[r * 4 + 1];
            int t = cornerOf[v * U + u];
            if (t >= 0 && bdu[t] == fresh.rects[r * 4 + 2] && bdv[t] == fresh.rects[r * 4 + 3]
                    && bl[t] == slice[v * U + u]) {
                keep[t] = true;
            } else {
                fresh2++;
            }
        }
        return fresh2;
    }

    private void closeUnkept(Block b, int au, int av, int axis, int w, RegionList out) {
        int m = 0;
        for (int t = 0; t < active; t++) {
            if (keep[t]) {
                bu[m] = bu[t];
                bv[m] = bv[t];
                bdu[m] = bdu[t];
                bdv[m] = bdv[t];
                bl[m] = bl[t];
                bw[m] = bw[t];
                m++;
            } else {
                b.emit(out, au, av, axis, bu[t], bv[t], bw[t], bdu[t], bdv[t], w - bw[t], bl[t]);
            }
        }
        active = m;
    }

    private void openAll(Optimal2D p, int[] grid, int U, int w) {
        for (int r = 0; r < p.count; r++) {
            int u = p.rects[r * 4], v = p.rects[r * 4 + 1];
            open(u, v, p.rects[r * 4 + 2], p.rects[r * 4 + 3], grid[v * U + u], w);
        }
    }

    private void openUnmatched(int U, int w) {
        int before = active;
        if (next.length < fresh.count + 1) {
            next = new int[fresh.count * 2 + 1];
        }
        Arrays.fill(cornerOf, 0, Math.min(cornerOf.length, slice.length), -1);
        for (int t = 0; t < before; t++) {
            cornerOf[bv[t] * U + bu[t]] = t;
        }
        for (int r = 0; r < fresh.count; r++) {
            int u = fresh.rects[r * 4], v = fresh.rects[r * 4 + 1];
            int du = fresh.rects[r * 4 + 2], dv = fresh.rects[r * 4 + 3];
            int t = cornerOf[v * U + u];
            boolean repeated = t >= 0 && t < before && bdu[t] == du && bdv[t] == dv && bl[t] == slice[v * U + u];
            if (!repeated) {
                open(u, v, du, dv, slice[v * U + u], w);
            }
        }
    }

    private void open(int u, int v, int du, int dv, int label, int w) {
        if (active == bu.length) {
            int c = active * 2;
            bu = Arrays.copyOf(bu, c);
            bv = Arrays.copyOf(bv, c);
            bdu = Arrays.copyOf(bdu, c);
            bdv = Arrays.copyOf(bdv, c);
            bl = Arrays.copyOf(bl, c);
            bw = Arrays.copyOf(bw, c);
        }
        if (keep.length <= active) {
            keep = Arrays.copyOf(keep, active * 2 + 1);
        }
        bu[active] = u;
        bv[active] = v;
        bdu[active] = du;
        bdv[active] = dv;
        bl[active] = label;
        bw[active] = w;
        active++;
    }
}
