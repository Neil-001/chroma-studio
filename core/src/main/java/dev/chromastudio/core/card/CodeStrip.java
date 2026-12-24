package dev.chromastudio.core.card;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.zip.CRC32;

public final class CodeStrip {
    public static final int COLUMNS = 190;

    static final int MARK = 7, FEWEST_ROWS = 8, MOST_ROWS = 72;
    private static final int DATA_FROM = MARK + 1, DATA_TO = COLUMNS - MARK - 1, HEADER = 7;
    private static final double PARITY = 0.4, SMALLEST = 1.5;
    private static final int DARK = 128, MOST_MARKS = 2000, MARKS_TRIED = 40, PAIRS_TRIED = 64;

    public record Grid(int rows, boolean[] dark) {
        public boolean at(int column, int row) {
            return dark[row * COLUMNS + column];
        }
    }

    private record Block(int length, int parity) {}

    private record Mark(double x, double y, double unit) {}

    private CodeStrip() {}

    private static int bytes(int rows) {
        return rows * (DATA_TO - DATA_FROM) / 8;
    }

    private static List<Block> blocks(int rows) {
        int total = bytes(rows), count = (total + ReedSolomon.LONGEST - 1) / ReedSolomon.LONGEST;
        List<Block> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int length = total / count + (i < total % count ? 1 : 0);
            out.add(new Block(length, 2 * (int) (length * PARITY / 2)));
        }
        return out;
    }

    static int room(int rows) {
        return blocks(rows).stream().mapToInt(b -> b.length - b.parity).sum() - HEADER;
    }

    public static Optional<Grid> encode(byte[] payload) {
        int rows = FEWEST_ROWS;
        while (rows <= MOST_ROWS && room(rows) < payload.length) rows++;
        if (rows > MOST_ROWS) return Optional.empty();
        byte[] message = new byte[room(rows) + HEADER];
        CRC32 crc = new CRC32();
        crc.update(payload);
        message[0] = 1;
        message[1] = (byte) (payload.length >> 8);
        message[2] = (byte) payload.length;
        for (int i = 0; i < 4; i++) message[3 + i] = (byte) (crc.getValue() >> 24 - 8 * i);
        System.arraycopy(payload, 0, message, HEADER, payload.length);

        List<byte[]> words = new ArrayList<>();
        int at = 0;
        for (Block b : blocks(rows)) {
            byte[] data = Arrays.copyOfRange(message, at, at += b.length - b.parity);
            byte[] word = Arrays.copyOf(data, b.length);
            System.arraycopy(ReedSolomon.parity(data, b.parity), 0, word, data.length, b.parity);
            words.add(word);
        }
        boolean[] dark = new boolean[rows * COLUMNS];
        for (int y = 0; y < MARK; y++)
            for (int x = 0; x < MARK; x++) {
                int ring = Math.max(Math.abs(x - 3), Math.abs(y - 3));
                dark[y * COLUMNS + x] = dark[y * COLUMNS + COLUMNS - MARK + x] = ring != 2;
            }
        for (int i = 0; i < bytes(rows); i++) {
            int value = words.get(i % words.size())[i / words.size()] & 0xFF;
            for (int bit = 0; bit < 8; bit++) {
                int cell = i * 8 + bit, y = cell / (DATA_TO - DATA_FROM), x = DATA_FROM + cell % (DATA_TO - DATA_FROM);
                dark[y * COLUMNS + x] = (value >> 7 - bit & 1) == 1 ^ scrambled(x, y);
            }
        }
        return Optional.of(new Grid(rows, dark));
    }

    private static boolean scrambled(int x, int y) {
        int h = x * 0x9E3779B1 + y * 0x85EBCA77;
        h = (h ^ h >>> 15) * 0xC2B2AE3D;
        return (h >>> 17 & 1) == 1;
    }

    public static Optional<byte[]> decode(int[] argb, int width, int height) {
        int[] light = new int[argb.length];
        for (int i = 0; i < light.length; i++)
            light[i] = ((argb[i] >> 16 & 0xFF) * 299 + (argb[i] >> 8 & 0xFF) * 587 + (argb[i] & 0xFF) * 114) / 1000;
        List<Mark> marks = marks(light, width, height);
        int tried = 0;
        for (int i = 1; i < marks.size(); i++)
            for (int j = 0; j < i; j++) {
                Mark a = marks.get(i), b = marks.get(j), left = a.x < b.x ? a : b, right = a.x < b.x ? b : a;
                double unit = (right.x - left.x) / (COLUMNS - MARK), guess = (left.unit + right.unit) / 2;
                if (unit < SMALLEST || Math.abs(unit / guess - 1) > 0.15 || Math.abs(right.y - left.y) > 1.5 * unit)
                    continue;
                if (++tried > PAIRS_TRIED) return Optional.empty();
                Optional<byte[]> read = read(light, width, height, left, right, unit);
                if (read.isPresent()) return read;
            }
        return Optional.empty();
    }

    private static List<Mark> marks(int[] light, int width, int height) {
        List<Mark> out = new ArrayList<>();
        List<Integer> hits = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            int[] ends = new int[6];
            int runs = 0;
            boolean dark = false;
            for (int x = 0; x <= width; x++) {
                boolean now = x < width && light[y * width + x] < DARK;
                if (now == dark && x < width) continue;
                System.arraycopy(ends, 1, ends, 0, 5);
                ends[5] = x;
                runs++;
                if (dark && runs >= 6) {
                    double unit = unit(ends);
                    if (unit > 0) mark(light, width, height, (ends[0] + ends[5]) / 2.0, y, unit, out, hits);
                }
                dark = now;
            }
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) order.add(i);
        order.sort((a, b) -> Integer.compare(hits.get(b), hits.get(a)));
        return order.stream().limit(MARKS_TRIED).map(out::get).toList();
    }

    private static double unit(int[] ends) {
        double unit = (ends[5] - ends[0]) / (double) MARK;
        if (unit < SMALLEST) return 0;
        for (int i = 0; i < 5; i++) {
            double want = i == 2 ? 3 : 1;
            if (Math.abs((ends[i + 1] - ends[i]) / unit - want) > (i == 2 ? 0.9 : 0.7)) return 0;
        }
        return unit;
    }

    private static void mark(
            int[] light, int width, int height, double x, int y, double unit, List<Mark> out, List<Integer> hits) {
        int column = Math.min(width - 1, (int) x);
        if (light[y * width + column] >= DARK) return;
        int[] ends = new int[6];
        ends[2] = edge(light, width, height, column, y, -1);
        ends[1] = edge(light, width, height, column, ends[2], -1);
        ends[0] = edge(light, width, height, column, ends[1], -1);
        ends[3] = edge(light, width, height, column, y, 1);
        ends[4] = edge(light, width, height, column, ends[3], 1);
        ends[5] = edge(light, width, height, column, ends[4], 1);
        for (int i = 0; i < 3; i++) ends[i]++;
        double tall = unit(ends);
        if (tall == 0 || Math.abs(tall / unit - 1) > 0.4) return;
        Mark found = new Mark(x, (ends[0] + ends[5]) / 2.0, (unit + tall) / 2);
        for (int i = out.size() - 1; i >= 0; i--) {
            Mark m = out.get(i);
            int n = hits.get(i);
            if (Math.abs(m.x - found.x) > unit || Math.abs(m.y - found.y) > unit) continue;
            out.set(
                    i,
                    new Mark(
                            (m.x * n + found.x) / (n + 1),
                            (m.y * n + found.y) / (n + 1),
                            (m.unit * n + found.unit) / (n + 1)));
            hits.set(i, n + 1);
            return;
        }
        if (out.size() == MOST_MARKS) return;
        out.add(found);
        hits.add(1);
    }

    private static int edge(int[] light, int width, int height, int x, int y, int step) {
        if (y < 0 || y >= height) return y;
        boolean dark = light[y * width + x] < DARK;
        int at = y;
        while (at >= 0 && at < height && light[at * width + x] < DARK == dark) at += step;
        return at;
    }

    private static Optional<byte[]> read(int[] light, int width, int height, Mark left, Mark right, double unit) {
        double x0 = left.x - MARK / 2.0 * unit,
                y0 = left.y - MARK / 2.0 * unit,
                tilt = (right.y - left.y) / (right.x - left.x);
        int most = Math.min(MOST_ROWS, (int) Math.floor((height - y0) / unit + 0.5));
        boolean[] dark = new boolean[most * (DATA_TO - DATA_FROM)];
        for (int y = 0; y < most; y++)
            for (int x = DATA_FROM; x < DATA_TO; x++) {
                double cx = x0 + (x + 0.5) * unit, cy = y0 + (y + 0.5) * unit + (cx - left.x) * tilt, sum = 0;
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++)
                        sum += sample(light, width, height, cx + dx * unit / 5, cy + dy * unit / 5);
                dark[y * (DATA_TO - DATA_FROM) + x - DATA_FROM] = sum / 9 < DARK;
            }
        for (int rows = FEWEST_ROWS; rows <= most; rows++) {
            Optional<byte[]> payload = payload(dark, rows);
            if (payload.isPresent()) return payload;
        }
        return Optional.empty();
    }

    private static double sample(int[] light, int width, int height, double x, double y) {
        double px = Math.clamp(x - 0.5, 0, width - 1.0), py = Math.clamp(y - 0.5, 0, height - 1.0);
        int x0 = (int) px, y0 = (int) py, x1 = Math.min(width - 1, x0 + 1), y1 = Math.min(height - 1, y0 + 1);
        double fx = px - x0, fy = py - y0;
        return (light[y0 * width + x0] * (1 - fx) + light[y0 * width + x1] * fx) * (1 - fy)
                + (light[y1 * width + x0] * (1 - fx) + light[y1 * width + x1] * fx) * fy;
    }

    private static Optional<byte[]> payload(boolean[] dark, int rows) {
        List<Block> blocks = blocks(rows);
        List<byte[]> words = new ArrayList<>();
        for (Block b : blocks) words.add(new byte[b.length]);
        for (int i = 0; i < bytes(rows); i++) {
            int value = 0;
            for (int bit = 0; bit < 8; bit++) {
                int cell = i * 8 + bit;
                value = value << 1
                        | (dark[cell]
                                        ^ scrambled(
                                                DATA_FROM + cell % (DATA_TO - DATA_FROM), cell / (DATA_TO - DATA_FROM))
                                ? 1
                                : 0);
            }
            words.get(i % words.size())[i / words.size()] = (byte) value;
        }
        byte[] message = new byte[room(rows) + HEADER];
        int at = 0;
        for (int i = 0; i < words.size(); i++) {
            Block b = blocks.get(i);
            if (!ReedSolomon.repair(words.get(i), b.parity)) return Optional.empty();
            System.arraycopy(words.get(i), 0, message, at, b.length - b.parity);
            at += b.length - b.parity;
        }
        int length = (message[1] & 0xFF) << 8 | message[2] & 0xFF;
        if (message[0] != 1 || length > message.length - HEADER) return Optional.empty();
        byte[] payload = Arrays.copyOfRange(message, HEADER, HEADER + length);
        CRC32 crc = new CRC32();
        crc.update(payload);
        for (int i = 0; i < 4; i++)
            if (message[3 + i] != (byte) (crc.getValue() >> 24 - 8 * i)) return Optional.empty();
        return Optional.of(payload);
    }
}
