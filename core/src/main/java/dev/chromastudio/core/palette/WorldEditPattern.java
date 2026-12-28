package dev.chromastudio.core.palette;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WorldEditPattern {
    private static final String SEPARATORS = " ,";
    private static final Pattern WORD = Pattern.compile("[ ,]|[^ ,]+");

    private WorldEditPattern() {}

    public enum Kind {
        COMMAND,
        ARGUMENT,
        SHARE,
        BLOCK,
        SEPARATOR
    }

    public record Piece(Kind kind, String text) {}

    public static String of(Palette p) {
        return text(pattern(p));
    }

    public static String text(List<Piece> pieces) {
        StringBuilder out = new StringBuilder();
        for (Piece piece : pieces) out.append(piece.text());
        return out.toString();
    }

    public static List<Piece> pieces(String before, Palette p, String after) {
        if (!WorldEditPreset.isCommand(before)) throw new IllegalArgumentException("Not a command: " + before);
        if (p.entries.isEmpty()) throw new IllegalArgumentException("The palette is empty");
        List<Piece> out = typed(before, Kind.COMMAND);
        out.add(new Piece(Kind.SEPARATOR, " "));
        out.addAll(pattern(p));
        if (!after.isBlank()) {
            out.add(new Piece(Kind.SEPARATOR, " "));
            out.addAll(typed(after, Kind.ARGUMENT));
        }
        return out;
    }

    private static List<Piece> typed(String text, Kind first) {
        List<Piece> out = new ArrayList<>();
        Matcher m = WORD.matcher(text.strip());
        while (m.find()) {
            boolean separator = SEPARATORS.indexOf(m.group().charAt(0)) >= 0;
            out.add(new Piece(separator ? Kind.SEPARATOR : out.isEmpty() ? first : Kind.ARGUMENT, m.group()));
        }
        return out;
    }

    private static List<Piece> pattern(Palette p) {
        List<PaletteEntry> entries = p.entries;
        boolean even = entries.stream().allMatch(e -> e.weight() == 1);
        int[] shares = even ? null : entries.size() > 100 ? weights(entries) : percentages(entries);
        List<Piece> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) out.add(new Piece(Kind.SEPARATOR, ","));
            if (shares != null) out.add(new Piece(Kind.SHARE, shares[i] + "%"));
            out.add(new Piece(Kind.BLOCK, entries.get(i).shortIdWithProperties()));
        }
        return out;
    }

    private static int[] weights(List<PaletteEntry> entries) {
        return entries.stream().mapToInt(PaletteEntry::weight).toArray();
    }

    private static int[] percentages(List<PaletteEntry> entries) {
        int n = entries.size();
        long total = 0;
        for (PaletteEntry e : entries) total += e.weight();
        int[] out = new int[n];
        long[] remainder = new long[n];
        int left = 100;
        for (int i = 0; i < n; i++) {
            long scaled = entries.get(i).weight() * 100L;
            out[i] = (int) (scaled / total);
            remainder[i] = scaled % total;
            left -= out[i];
        }
        for (; left > 0; left--) {
            int best = 0;
            for (int i = 1; i < n; i++) if (remainder[i] > remainder[best]) best = i;
            out[best]++;
            remainder[best] = -1;
        }
        for (int i = 0; i < n; i++) {
            if (out[i] > 0) continue;
            int largest = 0;
            for (int j = 1; j < n; j++) if (out[j] > out[largest]) largest = j;
            out[largest]--;
            out[i] = 1;
        }
        return out;
    }
}
