import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/**
 * Independent checker: java Validator <file.in> <file.out>.
 * Deliberately shares no parsing code with the compressor.
 */
public final class Validator {
    static final class Result {
        boolean ok;
        String reason = "";
        long regions;
        long cells;

        double ratio() {
            return cells == 0 ? 0 : (double) regions / cells;
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("Usage: java Validator <file.in> <file.out>");
            System.exit(2);
        }
        Result r = check(Files.readAllBytes(Paths.get(args[0])), Files.readAllBytes(Paths.get(args[1])));
        System.out.println((r.ok ? "OK" : "FAIL: " + r.reason)
                + " regions=" + r.regions + " cells=" + r.cells
                + " ratio=" + String.format(java.util.Locale.ROOT, "%.6f", r.ratio()));
        System.exit(r.ok ? 0 : 1);
    }

    static Result check(byte[] in, byte[] out) {
        Result res = new Result();
        int[] cursor = {0};
        String[] head = nextLine(in, cursor).split(",", -1);
        if (head.length != 6) {
            throw new IllegalArgumentException("Bad input header");
        }
        int X = Integer.parseInt(head[0]), Y = Integer.parseInt(head[1]), Z = Integer.parseInt(head[2]);
        int PX = Integer.parseInt(head[3]), PY = Integer.parseInt(head[4]), PZ = Integer.parseInt(head[5]);
        if (X % PX != 0 || Y % PY != 0 || Z % PZ != 0) {
            throw new IllegalArgumentException("Parent size does not divide map size");
        }

        Map<Integer, Integer> tagToId = new HashMap<>();
        Map<String, Integer> labelToId = new HashMap<>();
        for (String line = nextLine(in, cursor); !line.isEmpty(); line = nextLine(in, cursor)) {
            int comma = line.indexOf(',');
            String label = line.substring(comma + 1);
            Integer id = labelToId.get(label);
            if (id == null) {
                id = labelToId.size();
                labelToId.put(label, id);
            }
            tagToId.put((int) line.charAt(0), id);
        }
        int[] byTag = new int[256];
        java.util.Arrays.fill(byTag, -1);
        for (Map.Entry<Integer, Integer> e : tagToId.entrySet()) {
            byTag[e.getKey() & 0xFF] = e.getValue();
        }

        int total = X * Y * Z;
        byte[] grid = new byte[total];
        int p = cursor[0];
        for (int z = 0, n = 0; z < Z; z++) {
            for (int y = 0; y < Y; y++) {
                for (int x = 0; x < X; x++) {
                    int id = byTag[in[p++] & 0xFF];
                    if (id < 0) {
                        throw new IllegalArgumentException("Unknown input tag at " + x + "," + y + "," + z);
                    }
                    grid[n++] = (byte) id;
                }
                while (p < in.length && (in[p] == '\r' || in[p] == '\n')) {
                    p++;
                }
            }
        }
        res.cells = total;

        boolean[] covered = new boolean[total];
        int fields = Z == 1 ? 5 : 7;
        int[] v = new int[6];
        int pos = 0, lineNo = 0;
        long coveredCount = 0;
        while (pos < out.length) {
            lineNo++;
            int end = pos;
            while (end < out.length && out[end] != '\n') {
                end++;
            }
            int stop = end > pos && out[end - 1] == '\r' ? end - 1 : end;
            int numbers = fields - 1, q = pos;
            for (int i = 0; i < numbers; i++) {
                int start = q, value = 0;
                while (q < stop && out[q] >= '0' && out[q] <= '9' && q - start < 5) {
                    value = value * 10 + out[q++] - '0';
                }
                if (q == start || q >= stop || out[q] != ',') {
                    return fail(res, lineNo, "expected " + fields + " comma-separated fields");
                }
                q++;
                v[i] = value;
            }
            String label = new String(out, q, stop - q, StandardCharsets.UTF_8);
            if (label.indexOf(',') >= 0) {
                return fail(res, lineNo, "too many fields");
            }
            Integer id = labelToId.get(label);
            int x = v[0], y = v[1], z = Z == 1 ? 0 : v[2];
            int w = Z == 1 ? v[2] : v[3], h = Z == 1 ? v[3] : v[4], d = Z == 1 ? 1 : v[5];
            res.regions++;
            if (w <= 0 || h <= 0 || d <= 0) {
                return fail(res, lineNo, "non-positive size");
            }
            if (x + w > X || y + h > Y || z + d > Z) {
                return fail(res, lineNo, "outside the model");
            }
            if (x / PX != (x + w - 1) / PX || y / PY != (y + h - 1) / PY || z / PZ != (z + d - 1) / PZ) {
                return fail(res, lineNo, "crosses a parent boundary");
            }
            if (id == null) {
                return fail(res, lineNo, "unknown label '" + label + "'");
            }
            for (int c = z; c < z + d; c++) {
                for (int b = y; b < y + h; b++) {
                    int row = (c * Y + b) * X;
                    for (int a = x; a < x + w; a++) {
                        if (grid[row + a] != id) {
                            return fail(res, lineNo, "wrong label at " + a + "," + b + "," + c);
                        }
                        if (covered[row + a]) {
                            return fail(res, lineNo, "overlap at " + a + "," + b + "," + c);
                        }
                        covered[row + a] = true;
                    }
                }
            }
            coveredCount += (long) w * h * d;
            pos = end + 1;
        }
        if (coveredCount != total) {
            for (int i = 0; i < total; i++) {
                if (!covered[i]) {
                    int x = i % X, y = i / X % Y, z = i / X / Y;
                    res.reason = "gap at " + x + "," + y + "," + z;
                    return res;
                }
            }
        }
        res.ok = true;
        return res;
    }

    private static Result fail(Result res, int line, String why) {
        res.reason = "line " + line + ": " + why;
        return res;
    }

    private static String nextLine(byte[] b, int[] cursor) {
        int s = cursor[0], e = s;
        while (e < b.length && b[e] != '\n') {
            e++;
        }
        cursor[0] = Math.min(e + 1, b.length);
        return new String(b, s, e - s, StandardCharsets.UTF_8).trim();
    }
}
