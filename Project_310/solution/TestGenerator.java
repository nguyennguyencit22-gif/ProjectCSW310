import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;

/**
 * Reproducible map generator.
 *   java TestGenerator suite <dir>
 *   java TestGenerator <type> X Y Z PX PY PZ labels seed <file>
 * Types: uniform, checker, random, blobs, layered.
 */
public final class TestGenerator {
    private static final String[] NAMES = {"sea", "land", "forest", "sand", "rock", "ice"};
    private static final String TAGS = "ABCDEF";

    public static void main(String[] args) throws IOException {
        if (args.length == 2 && args[0].equals("suite")) {
            suite(Paths.get(args[1]));
        } else if (args.length == 10) {
            int[] a = new int[8];
            for (int i = 0; i < 8; i++) {
                a[i] = Integer.parseInt(args[i + 1]);
            }
            write(Paths.get(args[9]), args[0], a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7]);
        } else {
            System.err.println("Usage: java TestGenerator suite <dir>");
            System.err.println("   or: java TestGenerator <type> X Y Z PX PY PZ labels seed <file>");
            System.exit(2);
        }
    }

    private static void suite(Path dir) throws IOException {
        Files.createDirectories(dir);
        Object[][] cases = {
            {"edge_1x1x1", "uniform", 1, 1, 1, 1, 1, 1, 1},
            {"edge_line_4096", "random", 4096, 1, 1, 4096, 1, 1, 6},
            {"edge_column_4096", "random", 1, 4096, 1, 1, 4096, 1, 6},
            {"edge_depth_64", "random", 1, 1, 64, 1, 1, 64, 6},
            {"edge_parent_unit", "random", 16, 16, 8, 1, 1, 1, 6},
            {"edge_one_label_max", "uniform", 2048, 2048, 1, 2048, 2048, 1, 1},
            {"max2d_checker", "checker", 2048, 2048, 1, 2048, 2048, 1, 2},
            {"max2d_wide_random", "random", 4096, 1024, 1, 4096, 1024, 1, 6},
            {"max2d_random_blocks", "random", 2048, 2048, 1, 32, 32, 1, 6},
            {"max2d_blobs_whole", "blobs", 2048, 2048, 1, 2048, 2048, 1, 6},
            {"max2d_blobs_blocks", "blobs", 4096, 1024, 1, 64, 64, 1, 6},
            {"max3d_checker", "checker", 512, 128, 64, 512, 128, 64, 2},
            {"max3d_random_whole", "random", 512, 128, 64, 512, 128, 64, 6},
            {"max3d_random_blocks", "random", 256, 256, 64, 32, 32, 8, 6},
            {"max3d_blobs_whole", "blobs", 256, 256, 64, 256, 256, 64, 6},
            {"max3d_blobs_blocks", "blobs", 256, 256, 64, 32, 32, 16, 6},
            {"max3d_layered_whole", "layered", 256, 256, 64, 256, 256, 64, 6},
            {"max3d_layered_blocks", "layered", 512, 128, 64, 64, 64, 8, 6},
        };
        int seed = 310;
        for (Object[] c : cases) {
            write(dir.resolve(c[0] + ".in"), (String) c[1], (int) c[2], (int) c[3], (int) c[4],
                    (int) c[5], (int) c[6], (int) c[7], (int) c[8], seed++);
        }
    }

    private static void write(Path file, String type, int X, int Y, int Z, int PX, int PY, int PZ,
                              int labels, long seed) throws IOException {
        byte[] grid = generate(type, X, Y, Z, labels, new Random(seed));
        try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(file), 1 << 16)) {
            writeInput(os, grid, X, Y, Z, PX, PY, PZ, labels);
        }
    }

    static byte[] toInput(byte[] grid, int X, int Y, int Z, int PX, int PY, int PZ, int labels) {
        ByteArrayOutputStream os = new ByteArrayOutputStream(grid.length + Y * Z * 2 + 128);
        try {
            writeInput(os, grid, X, Y, Z, PX, PY, PZ, labels);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return os.toByteArray();
    }

    private static void writeInput(OutputStream os, byte[] grid, int X, int Y, int Z,
                                   int PX, int PY, int PZ, int labels) throws IOException {
        StringBuilder head = new StringBuilder();
        head.append(X).append(',').append(Y).append(',').append(Z).append(',')
                .append(PX).append(',').append(PY).append(',').append(PZ).append("\r\n");
        for (int i = 0; i < labels; i++) {
            head.append(TAGS.charAt(i)).append(',').append(NAMES[i]).append("\r\n");
        }
        head.append("\r\n");
        os.write(head.toString().getBytes(StandardCharsets.US_ASCII));
        byte[] row = new byte[X + 2];
        row[X] = '\r';
        row[X + 1] = '\n';
        for (int z = 0, n = 0; z < Z; z++) {
            for (int y = 0; y < Y; y++) {
                for (int x = 0; x < X; x++) {
                    row[x] = (byte) TAGS.charAt(grid[n++]);
                }
                os.write(row);
            }
            if (z + 1 < Z) {
                os.write('\r');
                os.write('\n');
            }
        }
    }

    static byte[] generate(String type, int X, int Y, int Z, int labels, Random rnd) {
        byte[] g = new byte[X * Y * Z];
        switch (type) {
            case "uniform":
                break;
            case "checker":
                for (int z = 0, n = 0; z < Z; z++) {
                    for (int y = 0; y < Y; y++) {
                        for (int x = 0; x < X; x++) {
                            g[n++] = (byte) ((x + y + z) % Math.max(2, labels) == 0 ? 0 : Math.min(1, labels - 1));
                        }
                    }
                }
                break;
            case "random":
                for (int i = 0; i < g.length; i++) {
                    g[i] = (byte) rnd.nextInt(labels);
                }
                break;
            case "blobs":
                blobs(g, X, Y, Z, labels, rnd);
                break;
            case "layered":
                layered(g, X, Y, Z, labels, rnd);
                break;
            default:
                throw new IllegalArgumentException("Unknown type " + type);
        }
        return g;
    }

    /** Large boxes and ellipsoids painted over a background. */
    private static void blobs(byte[] g, int X, int Y, int Z, int labels, Random rnd) {
        int shapes = Math.max(4, (int) Math.cbrt(g.length) * 2);
        for (int s = 0; s < shapes; s++) {
            int rx = 1 + rnd.nextInt(Math.max(1, X / 4));
            int ry = 1 + rnd.nextInt(Math.max(1, Y / 4));
            int rz = 1 + rnd.nextInt(Math.max(1, Z / 2));
            int cx = rnd.nextInt(X), cy = rnd.nextInt(Y), cz = rnd.nextInt(Z);
            byte label = (byte) rnd.nextInt(labels);
            boolean ellipsoid = rnd.nextBoolean();
            for (int z = Math.max(0, cz - rz); z <= Math.min(Z - 1, cz + rz); z++) {
                for (int y = Math.max(0, cy - ry); y <= Math.min(Y - 1, cy + ry); y++) {
                    for (int x = Math.max(0, cx - rx); x <= Math.min(X - 1, cx + rx); x++) {
                        double a = (x - cx) / (double) rx, b = (y - cy) / (double) ry, c = (z - cz) / (double) rz;
                        if (!ellipsoid || a * a + b * b + c * c <= 1) {
                            g[(z * Y + y) * X + x] = label;
                        }
                    }
                }
            }
        }
    }

    /** Runs of identical slices with a little noise between runs. */
    private static void layered(byte[] g, int X, int Y, int Z, int labels, Random rnd) {
        byte[] base = new byte[X * Y];
        blobs(base, X, Y, 1, labels, rnd);
        int XY = X * Y;
        for (int z = 0; z < Z; z++) {
            if (z > 0 && rnd.nextInt(4) == 0) {
                int edits = 1 + rnd.nextInt(4);
                for (int e = 0; e < edits; e++) {
                    int w = 1 + rnd.nextInt(Math.max(1, X / 6)), h = 1 + rnd.nextInt(Math.max(1, Y / 6));
                    int x0 = rnd.nextInt(X), y0 = rnd.nextInt(Y);
                    byte label = (byte) rnd.nextInt(labels);
                    for (int y = y0; y < Math.min(Y, y0 + h); y++) {
                        for (int x = x0; x < Math.min(X, x0 + w); x++) {
                            base[y * X + x] = label;
                        }
                    }
                }
            }
            System.arraycopy(base, 0, g, z * XY, XY);
        }
    }
}
