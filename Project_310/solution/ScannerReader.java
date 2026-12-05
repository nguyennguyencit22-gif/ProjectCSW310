import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/** Reads the map format with java.util.Scanner, one line at a time; tolerates CRLF, spaces and commas between cells. */
final class ScannerReader {
    private static final byte UNKNOWN = -1;
    private static final byte SKIP = -2;

    private final Scanner sc;

    ScannerReader(InputStream in) {
        this.sc = new Scanner(in, "UTF-8");
    }

    Model readModel() throws IOException {
        String header = nextNonBlankLine();
        if (header == null) {
            throw new IOException("Empty input");
        }
        String[] parts = header.split(",");
        if (parts.length != 6) {
            throw new IOException("Header must have 6 fields: " + header);
        }
        int[] dim = new int[6];
        for (int i = 0; i < 6; i++) {
            dim[i] = Integer.parseInt(parts[i].trim());
        }

        // lookup[c] = label index of tag character c
        byte[] lookup = new byte[256];
        Arrays.fill(lookup, UNKNOWN);
        lookup[' '] = lookup['\t'] = lookup['\r'] = lookup[','] = SKIP;

        List<String> names = new ArrayList<>();
        String line = nextNonBlankLine();
        while (line != null && !line.isEmpty()) {
            int comma = line.indexOf(',');
            if (comma != 1) {
                throw new IOException("Bad tag line: " + line);
            }
            lookup[line.charAt(0) & 0xFF] = (byte) names.size();
            names.add(line.substring(comma + 1).trim());
            line = sc.hasNextLine() ? sc.nextLine().trim() : null;
        }
        if (names.isEmpty()) {
            throw new IOException("Missing tag mapping");
        }

        // Cells follow row by row (first row is y = 0); blank lines between slices are skipped.
        byte[] cell = new byte[dim[0] * dim[1] * dim[2]];
        int n = 0;
        while (n < cell.length) {
            if (!sc.hasNextLine()) {
                throw new IOException("Expected " + cell.length + " cells, found " + n);
            }
            String row = sc.nextLine();
            for (int i = 0; i < row.length() && n < cell.length; i++) {
                char c = row.charAt(i);
                byte value = c < 256 ? lookup[c] : UNKNOWN;
                if (value >= 0) {
                    cell[n++] = value;
                } else if (value == UNKNOWN) {
                    throw new IOException("Unknown tag at cell " + n);
                }
            }
        }
        return new Model(dim[0], dim[1], dim[2], dim[3], dim[4], dim[5],
                cell, names.toArray(new String[0]));
    }

    private String nextNonBlankLine() {
        while (sc.hasNextLine()) {
            String line = sc.nextLine().trim();
            if (!line.isEmpty()) {
                return line;
            }
        }
        return null;
    }
}
