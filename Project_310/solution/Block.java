/** Local copy of one parent block, addressed as i = x + y * s[1] + z * s[2]. */
final class Block {
    final int[] n = new int[3];
    final int[] o = new int[3];
    final int[] s = new int[3];
    byte[] g = new byte[0];
    int size;

    /** Copies the block and returns true when every cell has the same label. */
    boolean load(Model m, int bx, int by, int bz) {
        n[0] = m.PX;
        n[1] = m.PY;
        n[2] = m.PZ;
        o[0] = bx;
        o[1] = by;
        o[2] = bz;
        s[0] = 1;
        s[1] = m.PX;
        s[2] = m.PX * m.PY;
        size = m.PX * m.PY * m.PZ;
        if (g.length < size) {
            g = new byte[size];
        }
        int k = 0;
        for (int z = bz; z < bz + m.PZ; z++) {
            for (int y = by; y < by + m.PY; y++) {
                System.arraycopy(m.cell, m.idx(bx, y, z), g, k, m.PX);
                k += m.PX;
            }
        }
        byte first = g[0];
        for (int i = 1; i < size; i++) {
            if (g[i] != first) {
                return false;
            }
        }
        return true;
    }

    /** Appends a box given in slice coordinates, where (au, av, aw) name the real axes. */
    void emit(RegionList out, int au, int av, int aw, int u, int v, int w, int du, int dv, int dw, int label) {
        int[] p = new int[3];
        int[] l = new int[3];
        p[au] = u;
        p[av] = v;
        p[aw] = w;
        l[au] = du;
        l[av] = dv;
        l[aw] = dw;
        out.add(o[0] + p[0], o[1] + p[1], o[2] + p[2], l[0], l[1], l[2], label);
    }
}
