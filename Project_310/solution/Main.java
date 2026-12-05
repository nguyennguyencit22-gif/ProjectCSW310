import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class Main {
    /** After this much time, remaining blocks use the plain greedy fallback. */
    private static final long OPTIMIZER_BUDGET_NANOS = 2_000_000_000L;

    public static void main(String[] args) throws IOException {
        final long start = System.nanoTime();
        String algo = args.length > 0 ? args[0] : "full";
        try (FileOutputStream out = new FileOutputStream(FileDescriptor.out)) {
            run(System.in, out, algo, start);
        }
    }

    /** The optional algorithm name exists only for experiments; the graded run uses "full". */
    static void run(InputStream in, OutputStream out, String algo, long start) throws IOException {
        Model model = new ScannerReader(in).readModel();
        long deadline = start + OPTIMIZER_BUDGET_NANOS;
        BlockCompressor fallback = new GreedyCompressor();
        BlockCompressor optimizer = algo.equals("greedy") ? fallback : new HybridCompressor(algo, deadline);

        RegionList regions = new RegionList(Math.min(1 << 16, model.cellCount()));
        for (int bz = 0; bz < model.Z; bz += model.PZ) {
            for (int by = 0; by < model.Y; by += model.PY) {
                for (int bx = 0; bx < model.X; bx += model.PX) {
                    compressBlock(model, bx, by, bz, optimizer, fallback, regions, deadline);
                }
            }
        }
        new RegionWriter(out).write(model, regions);
    }

    private static void compressBlock(Model m, int bx, int by, int bz, BlockCompressor optimizer,
                                      BlockCompressor fallback, RegionList out, long deadline) {
        if (System.nanoTime() > deadline) {
            fallback.compress(m, bx, by, bz, out);
            return;
        }
        int mark = out.size();
        try {
            optimizer.compress(m, bx, by, bz, out);
        } catch (Throwable t) {
            out.truncate(mark); // discard the failed block's partial result
            fallback.compress(m, bx, by, bz, out);
        }
    }
}
