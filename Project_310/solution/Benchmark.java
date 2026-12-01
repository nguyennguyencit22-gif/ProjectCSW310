import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Runs "java Main" as a real process (JVM startup included) and validates each output.
 *   java Benchmark <testDir> [runs=3] [algo=full] [out.csv] [public]
 * "public" restricts the run to the graded inputs 2.in through 17.in.
 */
public final class Benchmark {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: java Benchmark <testDir> [runs=3] [algo=full] [out.csv] [public]");
            System.exit(2);
        }
        Path dir = Paths.get(args[0]);
        int runs = args.length > 1 ? Integer.parseInt(args[1]) : 3;
        String algo = args.length > 2 ? args[2] : "full";
        String csv = args.length > 3 && !args[3].equals("-") ? args[3] : null;
        boolean publicOnly = args.length > 4 && args[4].equals("public");

        List<Path> inputs;
        try (Stream<Path> s = Files.list(dir)) {
            inputs = s.filter(p -> p.getFileName().toString().endsWith(".in"))
                    .filter(p -> !publicOnly || isPublic(p))
                    .sorted(Benchmark::compareNames)
                    .collect(Collectors.toList());
        }

        Path tmp = Files.createTempFile("csw310", ".out");
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        List<String> rows = new ArrayList<>();
        rows.add("test,dim,cells,regions,ratio,time_ms,max_ms,status");
        long[] regions = new long[2], cells = new long[2];
        long totalMs = 0;
        int failures = 0;

        for (Path in : inputs) {
            long[] times = new long[runs];
            boolean crashed = false;
            for (int r = 0; r < runs; r++) {
                ProcessBuilder pb = new ProcessBuilder(java, "-cp", ".", "Main", algo);
                pb.redirectInput(in.toFile());
                pb.redirectOutput(tmp.toFile());
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                long t0 = System.nanoTime();
                int code = pb.start().waitFor();
                times[r] = (System.nanoTime() - t0) / 1_000_000;
                crashed |= code != 0;
            }
            Arrays.sort(times);
            long median = times[runs / 2];
            Validator.Result v = Validator.check(Files.readAllBytes(in), Files.readAllBytes(tmp));
            boolean ok = v.ok && !crashed && times[runs - 1] < 5000;
            int dim = firstLineDepth(in) == 1 ? 0 : 1;
            regions[dim] += v.regions;
            cells[dim] += v.cells;
            totalMs += median;
            failures += ok ? 0 : 1;
            String status = ok ? "OK" : "FAIL " + (crashed ? "crash " : "")
                    + (times[runs - 1] >= 5000 ? "timeout " : "") + v.reason;
            String row = String.format(Locale.ROOT, "%s,%s,%d,%d,%.6f,%d,%d,%s",
                    in.getFileName(), dim == 0 ? "2D" : "3D", v.cells, v.regions, v.ratio(),
                    median, times[runs - 1], status);
            rows.add(row);
            System.out.println(row);
        }
        Files.deleteIfExists(tmp);

        double r2 = cells[0] == 0 ? 0 : (double) regions[0] / cells[0];
        double r3 = cells[1] == 0 ? 0 : (double) regions[1] / cells[1];
        String summary = String.format(Locale.ROOT,
                "SUMMARY algo=%s regions2D=%d regions3D=%d ratio2D=%.6f ratio3D=%.6f score=%.6f totalMs=%d failed=%d",
                algo, regions[0], regions[1], r2, r3, 0.30 * r2 + 0.70 * r3, totalMs, failures);
        System.out.println(summary);
        if (csv != null) {
            try (PrintWriter w = new PrintWriter(new File(csv), "UTF-8")) {
                rows.forEach(w::println);
                w.println("# " + summary);
            }
        }
        System.exit(failures == 0 ? 0 : 1);
    }

    private static boolean isPublic(Path p) {
        String n = p.getFileName().toString().replace(".in", "");
        if (!n.matches("\\d+")) {
            return false;
        }
        int v = Integer.parseInt(n);
        return v >= 2 && v <= 17;
    }

    private static int compareNames(Path a, Path b) {
        String x = a.getFileName().toString().replace(".in", "");
        String y = b.getFileName().toString().replace(".in", "");
        if (x.matches("\\d+") && y.matches("\\d+")) {
            return Integer.compare(Integer.parseInt(x), Integer.parseInt(y));
        }
        return x.compareTo(y);
    }

    private static int firstLineDepth(Path in) throws IOException {
        try (java.io.BufferedReader r = Files.newBufferedReader(in)) {
            return Integer.parseInt(r.readLine().trim().split(",")[2]);
        }
    }
}
