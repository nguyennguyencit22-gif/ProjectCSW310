import java.util.Arrays;

/** Greedy box growth with a configurable axis order. */
final class MultiOrderGreedy {
    static final int[][] ORDERS_3D = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}};
    static final int[][] ORDERS_2D = {{0, 1, 2}, {1, 0, 2}};

    private boolean[] used = new boolean[0];
    private final int[] len = new int[3];
    private final int[] at = new int[3];

    void solve(Block b, int[] order, RegionList out) {
        if (used.length < b.size) {
            used = new boolean[b.size];
        } else {
            Arrays.fill(used, 0, b.size, false);
        }
        final byte[] g = b.g;
        final int[] n = b.n, s = b.s;
        int i = 0;
        for (at[2] = 0; at[2] < n[2]; at[2]++) {
            for (at[1] = 0; at[1] < n[1]; at[1]++) {
                for (at[0] = 0; at[0] < n[0]; at[0]++, i++) {
                    if (used[i]) {
                        continue;
                    }
                    byte label = g[i];
                    len[0] = len[1] = len[2] = 1;
                    for (int axis : order) {
                        while (at[axis] + len[axis] < n[axis] && faceFree(g, s, i, axis, label)) {
                            len[axis]++;
                        }
                    }
                    for (int c = 0; c < len[2]; c++) {
                        for (int r = 0; r < len[1]; r++) {
                            int from = i + c * s[2] + r * s[1];
                            Arrays.fill(used, from, from + len[0], true);
                        }
                    }
                    out.add(b.o[0] + at[0], b.o[1] + at[1], b.o[2] + at[2], len[0], len[1], len[2], label);
                }
            }
        }
    }

    private boolean faceFree(byte[] g, int[] s, int i, int axis, byte label) {
        int p = (axis + 1) % 3, q = (axis + 2) % 3;
        int base = i + len[axis] * s[axis];
        for (int b = 0; b < len[q]; b++) {
            int k = base + b * s[q];
            for (int a = 0; a < len[p]; a++, k += s[p]) {
                if (used[k] || g[k] != label) {
                    return false;
                }
            }
        }
        return true;
    }
}
