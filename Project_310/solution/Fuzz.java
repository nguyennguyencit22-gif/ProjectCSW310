import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Random;

/**
 * Randomized checks: java Fuzz [cases=2000] [seed=310].
 * Every output must validate and never use more regions than plain greedy.
 * Small 2D maps with one parent must also match an exhaustive minimum.
 * The first failing input is saved as fuzz_fail.in.
 */
public final class Fuzz {
    private static final String[] TYPES = {"random", "blobs", "layered", "checker", "uniform"};

    public static void main(String[] args) throws Exception {
        int cases = args.length > 0 ? Integer.parseInt(args[0]) : 2000;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 310;
        Random rnd = new Random(seed);
        long exact = 0, fullRegions = 0, greedyRegions = 0;

        for (int t = 0; t < cases; t++) {
            boolean is2D = rnd.nextBoolean();
            int X = 1 + rnd.nextInt(is2D ? 7 : 12);
            int Y = 1 + rnd.nextInt(is2D ? 7 : 12);
            int Z = is2D ? 1 : 2 + rnd.nextInt(7);
            int PX = divisor(X, rnd), PY = divisor(Y, rnd), PZ = divisor(Z, rnd);
            if (is2D && rnd.nextBoolean()) {
                PX = X;
                PY = Y;
            }
            int labels = 1 + rnd.nextInt(6);
            String type = TYPES[rnd.nextInt(TYPES.length)];
            byte[] grid = TestGenerator.generate(type, X, Y, Z, labels, new Random(rnd.nextLong()));
            byte[] input = TestGenerator.toInput(grid, X, Y, Z, PX, PY, PZ, labels);

            Validator.Result full = run(input, "full");
            Validator.Result greedy = run(input, "greedy");
            String error = null;
            if (!full.ok) {
                error = "full invalid: " + full.reason;
            } else if (!greedy.ok) {
                error = "greedy invalid: " + greedy.reason;
            } else if (full.regions > greedy.regions) {
                error = "full worse than greedy: " + full.regions + " > " + greedy.regions;
            } else if (is2D && PX == X && PY == Y && X * Y <= 30) {
                int best = bruteMinimum(grid, X, Y);
                exact++;
                if (full.regions != best) {
                    error = "not minimal: " + full.regions + " vs " + best;
                }
            }
            if (error != null) {
                Files.write(Paths.get("fuzz_fail.in"), input);
                System.out.println("FAIL case " + t + " (" + type + "): " + error);
                System.exit(1);
            }
            fullRegions += full.regions;
            greedyRegions += greedy.regions;
        }
        System.out.println("OK cases=" + cases + " seed=" + seed + " exact2D=" + exact
                + " fullRegions=" + fullRegions + " greedyRegions=" + greedyRegions);
    }

    private static Validator.Result run(byte[] input, String algo) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Main.run(new ByteArrayInputStream(input), out, algo, System.nanoTime());
        return Validator.check(input, out.toByteArray());
    }

    private static int divisor(int n, Random rnd) {
        int d;
        do {
            d = 1 + rnd.nextInt(n);
        } while (n % d != 0);
        return d;
    }

    /** Exhaustive branch and bound over rectangles anchored at the first uncovered cell. */
    private static int bruteMinimum(byte[] g, int W, int H) {
        int[] best = {W * H};
        search(g, new boolean[W * H], W, H, 0, 0, best);
        return best[0];
    }

    private static void search(byte[] g, boolean[] used, int W, int H, int from, int count, int[] best) {
        while (from < W * H && used[from]) {
            from++;
        }
        if (from == W * H) {
            best[0] = Math.min(best[0], count);
            return;
        }
        if (count + 1 >= best[0]) {
            return;
        }
        int x0 = from % W, y0 = from / W;
        int maxW = W - x0;
        for (int h = 1; y0 + h <= H; h++) {
            int row = (y0 + h - 1) * W;
            int w = 0;
            while (w < maxW && !used[row + x0 + w] && g[row + x0 + w] == g[from]) {
                w++;
            }
            maxW = w;
            if (maxW == 0) {
                break;
            }
            for (int tryW = maxW; tryW >= 1; tryW--) {
                mark(used, W, x0, y0, tryW, h, true);
                search(g, used, W, H, from + 1, count + 1, best);
                mark(used, W, x0, y0, tryW, h, false);
            }
        }
    }

    private static void mark(boolean[] used, int W, int x, int y, int w, int h, boolean value) {
        for (int b = y; b < y + h; b++) {
            java.util.Arrays.fill(used, b * W + x, b * W + x + w, value);
        }
    }
}
