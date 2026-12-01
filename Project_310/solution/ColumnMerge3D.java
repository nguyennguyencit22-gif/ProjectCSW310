import java.util.Arrays;

/**
 * Groups columns along one axis by their exact label sequence, partitions the resulting
 * 2D class map optimally, then cuts each rectangle at the label changes of its column.
 */
final class ColumnMerge3D {
    private final Optimal2D opt = new Optimal2D();
    private int[] classes = new int[0], table = new int[0], rep = new int[0];

    void solve(Block b, int axis, long deadline, RegionList out) {
        final int au = axis == 0 ? 1 : 0, av = axis == 2 ? 1 : 2;
        final int U = b.n[au], V = b.n[av], W = b.n[axis], area = U * V;
        final int su = b.s[au], sv = b.s[av], sw = b.s[axis];
        final byte[] g = b.g;
        if (classes.length < area) {
            classes = new int[area];
            rep = new int[area];
            table = new int[Integer.highestOneBit(Math.max(1, area * 2 - 1)) << 1];
        }
        int mask = Integer.highestOneBit(Math.max(1, area * 2 - 1)) * 2 - 1;
        Arrays.fill(table, 0, mask + 1, -1);

        int classCount = 0;
        for (int v = 0, k = 0; v < V; v++) {
            for (int u = 0; u < U; u++, k++) {
                int base = u * su + v * sv;
                long hash = 1125899906842597L;
                for (int w = 0, i = base; w < W; w++, i += sw) {
                    hash = hash * 31 + g[i];
                }
                int slot = (int) (hash ^ hash >>> 32) & mask;
                while (true) {
                    int c = table[slot];
                    if (c < 0) {
                        table[slot] = classCount;
                        rep[classCount] = base;
                        classes[k] = classCount++;
                        break;
                    }
                    if (sameColumn(g, rep[c], base, sw, W)) {
                        classes[k] = c;
                        break;
                    }
                    slot = (slot + 1) & mask;
                }
            }
        }

        opt.solve(classes, U, V, deadline);
        for (int r = 0; r < opt.count; r++) {
            int u = opt.rects[r * 4], v = opt.rects[r * 4 + 1];
            int du = opt.rects[r * 4 + 2], dv = opt.rects[r * 4 + 3];
            int base = rep[classes[v * U + u]];
            int w = 0;
            while (w < W) {
                byte label = g[base + w * sw];
                int e = w + 1;
                while (e < W && g[base + e * sw] == label) {
                    e++;
                }
                b.emit(out, au, av, axis, u, v, w, du, dv, e - w, label);
                w = e;
            }
        }
    }

    private static boolean sameColumn(byte[] g, int a, int b, int step, int len) {
        for (int i = 0; i < len; i++, a += step, b += step) {
            if (g[a] != g[b]) {
                return false;
            }
        }
        return true;
    }
}
