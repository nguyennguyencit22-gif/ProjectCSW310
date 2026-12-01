import java.util.Arrays;

/**
 * Merges same-label boxes that share a complete face.
 * Each box is re-packed so that sorting places merge candidates next to each other.
 */
final class PostMerge {
    private long[] keys = new long[256];

    /** Stops between axis passes once the deadline expires; the list stays valid at every pass. */
    void merge(RegionList list, int from, long deadline) {
        int n = list.size() - from;
        if (n < 2) {
            return;
        }
        if (keys.length < n) {
            keys = new long[n];
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int axis = 0; axis < 3; axis++) {
                if (System.nanoTime() > deadline) {
                    return;
                }
                int after = mergeAxis(list, from, axis);
                changed |= after < list.size() - from;
                list.truncate(from);
                for (int i = 0; i < after; i++) {
                    addUnpacked(list, keys[i], axis);
                }
            }
        }
    }

    private int mergeAxis(RegionList list, int from, int axis) {
        int n = list.size() - from;
        for (int i = 0; i < n; i++) {
            keys[i] = pack(list.raw(from + i), axis);
        }
        Arrays.sort(keys, 0, n);
        final int lenBits = axis == 2 ? 6 : 12;
        final int prefixShift = 2 * lenBits;
        final long lenMask = (1L << lenBits) - 1;
        int m = 0;
        for (int i = 1; i < n; i++) {
            long a = keys[m], b = keys[i];
            long aPos = (a >>> lenBits) & lenMask, aLen = (a & lenMask) + 1;
            long bPos = (b >>> lenBits) & lenMask, bLen = (b & lenMask) + 1;
            if ((a >>> prefixShift) == (b >>> prefixShift) && aPos + aLen == bPos) {
                keys[m] = (a & ~lenMask) | (aLen + bLen - 1);
            } else {
                keys[++m] = b;
            }
        }
        return m + 1;
    }

    /** Layout: label | the two other coordinates and sizes | position and size along the axis. */
    private static long pack(long r, int axis) {
        long x = RegionList.x(r), y = RegionList.y(r), z = RegionList.z(r);
        long w = RegionList.w(r) - 1, h = RegionList.h(r) - 1, d = RegionList.d(r) - 1;
        long label = RegionList.label(r);
        switch (axis) {
            case 0:
                return label << 60 | y << 48 | z << 42 | h << 30 | d << 24 | x << 12 | w;
            case 1:
                return label << 60 | x << 48 | z << 42 | w << 30 | d << 24 | y << 12 | h;
            default:
                return label << 60 | x << 48 | y << 36 | w << 24 | h << 12 | z << 6 | d;
        }
    }

    private static void addUnpacked(RegionList out, long k, int axis) {
        int label = (int) (k >>> 60);
        switch (axis) {
            case 0:
                out.add((int) (k >>> 12) & 0xFFF, (int) (k >>> 48) & 0xFFF, (int) (k >>> 42) & 0x3F,
                        ((int) k & 0xFFF) + 1, ((int) (k >>> 30) & 0xFFF) + 1, ((int) (k >>> 24) & 0x3F) + 1, label);
                break;
            case 1:
                out.add((int) (k >>> 48) & 0xFFF, (int) (k >>> 12) & 0xFFF, (int) (k >>> 42) & 0x3F,
                        ((int) (k >>> 30) & 0xFFF) + 1, ((int) k & 0xFFF) + 1, ((int) (k >>> 24) & 0x3F) + 1, label);
                break;
            default:
                out.add((int) (k >>> 48) & 0xFFF, (int) (k >>> 36) & 0xFFF, (int) (k >>> 6) & 0x3F,
                        ((int) (k >>> 24) & 0xFFF) + 1, ((int) (k >>> 12) & 0xFFF) + 1, ((int) k & 0x3F) + 1, label);
                break;
        }
    }
}
