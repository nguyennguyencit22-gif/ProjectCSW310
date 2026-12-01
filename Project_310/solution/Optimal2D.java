import java.util.Arrays;

/**
 * Minimum rectangle partition of a labelled grid.
 * Concave vertices are joined by a maximum set of non-crossing chords, found through
 * Hopcroft-Karp and König's theorem; each remaining concave vertex gets one horizontal cut.
 * Cells with a negative value are masked: they are neither covered nor crossed.
 */
final class Optimal2D {
    /** Raised when the time budget expires, so the caller can keep its best complete result. */
    static final class Deadline extends RuntimeException {
        Deadline() {
            super("deadline", null, false, false);
        }
    }

    private static final byte RIGHT_WALL = 1, TOP_WALL = 2;

    int[] rects = new int[256]; // u, v, du, dv per rectangle
    int count;

    private byte[] wall = new byte[0];
    private byte[] type = new byte[0];
    private boolean[] done = new boolean[0];
    private int[] hAt = new int[0], vAt = new int[0];
    private int[] hLine = new int[16], hFrom = new int[16], hTo = new int[16];
    private int[] vLine = new int[16], vFrom = new int[16], vTo = new int[16];
    private int[] start = new int[17], adj = new int[64];
    private int[] matchH = new int[16], matchV = new int[16], dist = new int[16];
    private int[] ptr = new int[16], queue = new int[16], stackH = new int[16], stackV = new int[16];
    private int pathLimit; // BFS level at which the shortest augmenting paths end
    private boolean[] seenH = new boolean[16], seenV = new boolean[16];

    void solve(int[] g, int W, int H, long deadline) {
        count = 0;
        int cells = W * H, vertices = (W + 1) * (H + 1);
        if (wall.length < cells) {
            wall = new byte[cells];
            done = new boolean[cells];
        } else {
            Arrays.fill(wall, 0, cells, (byte) 0);
            Arrays.fill(done, 0, cells, false);
        }
        if (type.length < vertices) {
            type = new byte[vertices];
            hAt = new int[vertices];
            vAt = new int[vertices];
        } else {
            Arrays.fill(type, 0, vertices, (byte) 0);
        }

        for (int j = 0, c = 0; j < H; j++) {
            for (int i = 0; i < W; i++, c++) {
                byte f = 0;
                if (i + 1 < W && g[c] != g[c + 1]) {
                    f |= RIGHT_WALL;
                }
                if (j + 1 < H && g[c] != g[c + W]) {
                    f |= TOP_WALL;
                }
                wall[c] = f;
            }
        }

        int concave = classifyVertices(g, W, H);
        if (concave > 0) {
            int nh = findHorizontalChords(W, H, concave);
            int nv = findVerticalChords(W, H, concave);
            if (nh + nv > 0) {
                buildConflicts(W, nh, nv, vertices);
                maximumMatching(nh, nv, deadline);
                applyChords(W, nh, nv);
            }
            cutRemaining(W, H);
        }
        extract(g, W, H);
    }

    /** Vertex type: 0 = not concave; otherwise 4 | (extends right ? 1 : 0) | (extends up ? 2 : 0). */
    private int classifyVertices(int[] g, int W, int H) {
        int concave = 0;
        for (int j = 1; j < H; j++) {
            for (int i = 1; i < W; i++) {
                int ll = g[(j - 1) * W + i - 1], lr = g[(j - 1) * W + i];
                int ul = g[j * W + i - 1], ur = g[j * W + i];
                int t = 0;
                if (ll == lr && ll == ul && ur != ll && ll >= 0) {
                    t = 4;
                } else if (ll == lr && ll == ur && ul != ll && ll >= 0) {
                    t = 5;
                } else if (ll == ul && ll == ur && lr != ll && ll >= 0) {
                    t = 6;
                } else if (lr == ul && lr == ur && ll != lr && lr >= 0) {
                    t = 7;
                }
                if (t != 0) {
                    type[j * (W + 1) + i] = (byte) t;
                    concave++;
                }
            }
        }
        return concave;
    }

    private boolean verticalWallAt(int W, int i, int j) {
        return (wall[j * W + i - 1] & RIGHT_WALL) != 0 || (wall[(j - 1) * W + i - 1] & RIGHT_WALL) != 0;
    }

    private boolean horizontalWallAt(int W, int i, int j) {
        return (wall[(j - 1) * W + i] & TOP_WALL) != 0 || (wall[(j - 1) * W + i - 1] & TOP_WALL) != 0;
    }

    private int findHorizontalChords(int W, int H, int concave) {
        if (hLine.length < concave) {
            hLine = new int[concave];
            hFrom = new int[concave];
            hTo = new int[concave];
        }
        int n = 0;
        for (int j = 1; j < H; j++) {
            for (int i = 1; i < W; i++) {
                int t = type[j * (W + 1) + i];
                if (t == 0 || (t & 1) == 0) {
                    continue;
                }
                int k = i + 1;
                while (k < W && !verticalWallAt(W, k, j)) {
                    k++;
                }
                if (k < W) {
                    int e = type[j * (W + 1) + k];
                    if (e != 0 && (e & 1) == 0) {
                        hLine[n] = j;
                        hFrom[n] = i;
                        hTo[n++] = k;
                    }
                }
            }
        }
        return n;
    }

    private int findVerticalChords(int W, int H, int concave) {
        if (vLine.length < concave) {
            vLine = new int[concave];
            vFrom = new int[concave];
            vTo = new int[concave];
        }
        int n = 0;
        for (int i = 1; i < W; i++) {
            for (int j = 1; j < H; j++) {
                int t = type[j * (W + 1) + i];
                if (t == 0 || (t & 2) == 0) {
                    continue;
                }
                int k = j + 1;
                while (k < H && !horizontalWallAt(W, i, k)) {
                    k++;
                }
                if (k < H) {
                    int e = type[k * (W + 1) + i];
                    if (e != 0 && (e & 2) == 0) {
                        vLine[n] = i;
                        vFrom[n] = j;
                        vTo[n++] = k;
                    }
                }
            }
        }
        return n;
    }

    /** Each grid vertex lies on at most one chord per direction, so the graph has O(cells) edges. */
    private void buildConflicts(int W, int nh, int nv, int vertices) {
        Arrays.fill(vAt, 0, vertices, -1);
        for (int v = 0; v < nv; v++) {
            for (int j = vFrom[v]; j <= vTo[v]; j++) {
                vAt[j * (W + 1) + vLine[v]] = v;
            }
        }
        if (start.length < nh + 1) {
            start = new int[nh + 1];
        }
        int edges = 0;
        for (int h = 0; h < nh; h++) {
            start[h] = edges;
            int base = hLine[h] * (W + 1);
            for (int i = hFrom[h]; i <= hTo[h]; i++) {
                int v = vAt[base + i];
                if (v >= 0) {
                    if (edges == adj.length) {
                        adj = Arrays.copyOf(adj, edges * 2);
                    }
                    adj[edges++] = v;
                }
            }
        }
        start[nh] = edges;
    }

    private void maximumMatching(int nh, int nv, long deadline) {
        int size = Math.max(nh, nv) + 1;
        if (matchH.length < size) {
            matchH = new int[size];
            matchV = new int[size];
            dist = new int[size];
            ptr = new int[size];
            queue = new int[size];
            stackH = new int[size];
            stackV = new int[size];
            seenH = new boolean[size];
            seenV = new boolean[size];
        }
        Arrays.fill(matchH, 0, nh, -1);
        Arrays.fill(matchV, 0, nv, -1);
        for (int h = 0; h < nh; h++) {
            for (int e = start[h]; e < start[h + 1]; e++) {
                if (matchV[adj[e]] < 0) {
                    matchV[adj[e]] = h;
                    matchH[h] = adj[e];
                    break;
                }
            }
        }

        while (layer(nh)) {
            if (System.nanoTime() > deadline) {
                throw new Deadline();
            }
            System.arraycopy(start, 0, ptr, 0, nh);
            for (int h = 0; h < nh; h++) {
                if (matchH[h] < 0) {
                    augment(h);
                }
            }
        }

        // König: reachable H and unreachable V form a maximum independent set.
        Arrays.fill(seenH, 0, nh, false);
        Arrays.fill(seenV, 0, nv, false);
        int head = 0, tail = 0;
        for (int h = 0; h < nh; h++) {
            if (matchH[h] < 0) {
                seenH[h] = true;
                queue[tail++] = h;
            }
        }
        while (head < tail) {
            int h = queue[head++];
            for (int e = start[h]; e < start[h + 1]; e++) {
                int v = adj[e];
                if (!seenV[v]) {
                    seenV[v] = true;
                    int next = matchV[v];
                    if (next >= 0 && !seenH[next]) {
                        seenH[next] = true;
                        queue[tail++] = next;
                    }
                }
            }
        }
    }

    /** Builds BFS levels only as far as the shortest augmenting paths need. */
    private boolean layer(int nh) {
        pathLimit = Integer.MAX_VALUE;
        int head = 0, tail = 0;
        for (int h = 0; h < nh; h++) {
            if (matchH[h] < 0) {
                dist[h] = 0;
                queue[tail++] = h;
            } else {
                dist[h] = -1;
            }
        }
        while (head < tail) {
            int h = queue[head++];
            if (dist[h] > pathLimit) {
                break;
            }
            for (int e = start[h]; e < start[h + 1]; e++) {
                int next = matchV[adj[e]];
                if (next < 0) {
                    pathLimit = dist[h];
                } else if (dist[next] < 0) {
                    dist[next] = dist[h] + 1;
                    queue[tail++] = next;
                }
            }
        }
        return pathLimit != Integer.MAX_VALUE;
    }

    /** Iterative DFS along the BFS layers, so long paths cannot overflow the call stack. */
    private void augment(int root) {
        int sp = 0;
        stackH[0] = root;
        while (sp >= 0) {
            int h = stackH[sp];
            if (ptr[h] >= start[h + 1]) {
                dist[h] = -1;
                sp--;
                continue;
            }
            int v = adj[ptr[h]++];
            int next = matchV[v];
            if (next < 0) {
                stackV[sp] = v;
                for (int l = sp; l >= 0; l--) {
                    matchH[stackH[l]] = stackV[l];
                    matchV[stackV[l]] = stackH[l];
                }
                return;
            }
            if (dist[next] == dist[h] + 1 && dist[next] <= pathLimit) {
                stackV[sp] = v;
                stackH[++sp] = next;
            }
        }
    }

    private void applyChords(int W, int nh, int nv) {
        for (int h = 0; h < nh; h++) {
            if (seenH[h]) {
                int j = hLine[h];
                for (int i = hFrom[h]; i < hTo[h]; i++) {
                    wall[(j - 1) * W + i] |= TOP_WALL;
                }
                type[j * (W + 1) + hFrom[h]] = 0;
                type[j * (W + 1) + hTo[h]] = 0;
            }
        }
        for (int v = 0; v < nv; v++) {
            if (!seenV[v]) {
                int i = vLine[v];
                for (int j = vFrom[v]; j < vTo[v]; j++) {
                    wall[j * W + i - 1] |= RIGHT_WALL;
                }
                type[vFrom[v] * (W + 1) + i] = 0;
                type[vTo[v] * (W + 1) + i] = 0;
            }
        }
    }

    private void cutRemaining(int W, int H) {
        for (int j = 1; j < H; j++) {
            for (int i = 1; i < W; i++) {
                int t = type[j * (W + 1) + i];
                if (t == 0) {
                    continue;
                }
                if ((t & 1) != 0) {
                    for (int k = i; ; k++) {
                        wall[(j - 1) * W + k] |= TOP_WALL;
                        if (k + 1 == W || verticalWallAt(W, k + 1, j)) {
                            break;
                        }
                    }
                } else {
                    for (int k = i - 1; ; k--) {
                        wall[(j - 1) * W + k] |= TOP_WALL;
                        if (k == 0 || verticalWallAt(W, k, j)) {
                            break;
                        }
                    }
                }
            }
        }
    }

    private void extract(int[] g, int W, int H) {
        for (int j = 0, c = 0; j < H; j++) {
            for (int i = 0; i < W; i++, c++) {
                if (done[c] || g[c] < 0) {
                    continue;
                }
                int w = 1;
                while ((wall[c + w - 1] & RIGHT_WALL) == 0 && i + w < W) {
                    w++;
                }
                int h = 1;
                while ((wall[c + (h - 1) * W] & TOP_WALL) == 0 && j + h < H) {
                    h++;
                }
                for (int b = 0; b < h; b++) {
                    int row = c + b * W;
                    for (int a = 0; a < w; a++) {
                        int q = row + a;
                        boolean innerWall = (a + 1 < w && (wall[q] & RIGHT_WALL) != 0)
                                || (b + 1 < h && (wall[q] & TOP_WALL) != 0);
                        if (done[q] || g[q] != g[c] || innerWall) {
                            throw new IllegalStateException("Face is not a rectangle");
                        }
                        done[q] = true;
                    }
                }
                if ((count + 1) * 4 > rects.length) {
                    rects = Arrays.copyOf(rects, rects.length * 2);
                }
                rects[count * 4] = i;
                rects[count * 4 + 1] = j;
                rects[count * 4 + 2] = w;
                rects[count * 4 + 3] = h;
                count++;
            }
        }
    }
}
