package dev.chromastudio.core.ui;

import java.util.List;

public final class Reorder {
    private Reorder() {}

    public static int gap(double x, int pitch, int count) {
        return Math.clamp(Math.round(x / pitch), 0, count);
    }

    public static int row(double y, int rowHeight, int columns, int count) {
        return Math.clamp((int) Math.floor(y / rowHeight), 0, Math.max(0, (count - 1) / columns));
    }

    public static int gap(double x, double y, int pitch, int rowHeight, int columns, int count) {
        return Math.min(count, row(y, rowHeight, columns, count) * columns + gap(x, pitch, columns));
    }

    public static int target(int from, int gap) {
        return gap > from ? gap - 1 : gap;
    }

    public static <T> int move(List<T> items, int from, int gap) {
        int to = target(from, gap);
        if (to != from) items.add(to, items.remove(from));
        return to;
    }
}
