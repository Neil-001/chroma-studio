package dev.chromastudio.core.card;

import dev.chromastudio.core.palette.Palette;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;

public final class PaletteCard {
    public static final int WIDTH = 1200, PICTURE_W = 560, PICTURE_H = 480, TEXELS = 16;

    public record Block(int[] face, int rgb, String name, int share) {}

    public record Content(String title, String count, String more, String hint, int[] picture, List<Block> blocks) {}

    private static final int MARGIN = 30, GAP = 30, CELL = 6, PLATE = 12, BAND = 26, TITLE = 38;
    private static final int BACK = 0xFF16181D,
            WELL = 0xFF0D0F12,
            TEXT = 0xFFF2F3F5,
            DIM = 0xFF9AA5B3,
            LINE = 0xFF33373F,
            PAPER = 0xFFFFFFFF,
            INK = 0xFF000000;
    private static final int ONE_COLUMN = 10, ROWS = 12;

    private PaletteCard() {}

    public static Optional<BufferedImage> draw(Palette p, Content c) {
        return CodeStrip.encode(CardText.pack(p)).map(code -> draw(code, c));
    }

    public static Optional<Palette> read(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        return CodeStrip.decode(image.getRGB(0, 0, w, h, null, 0, w), w, h).flatMap(CardText::unpack);
    }

    private static BufferedImage draw(CodeStrip.Grid code, Content c) {
        int plateH = code.rows() * CELL + 2 * PLATE,
                bandY = MARGIN + PICTURE_H + GAP,
                plateY = bandY + BAND + GAP,
                height = plateY + plateH + 34;
        BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            fill(g, BACK, 0, 0, WIDTH, height);
            fill(g, WELL, MARGIN, MARGIN, PICTURE_W, PICTURE_H);
            BufferedImage picture = new BufferedImage(PICTURE_W, PICTURE_H, BufferedImage.TYPE_INT_ARGB);
            picture.setRGB(0, 0, PICTURE_W, PICTURE_H, c.picture(), 0, PICTURE_W);
            g.drawImage(picture, MARGIN, MARGIN, null);

            int left = MARGIN + PICTURE_W + GAP, room = WIDTH - MARGIN - left;
            int countW = width(g, font(Font.PLAIN, 18), c.count());
            text(g, font(Font.BOLD, TITLE - 4), c.title(), left, MARGIN + 30, room - countW - 16, TEXT);
            text(g, font(Font.PLAIN, 18), c.count(), WIDTH - MARGIN - countW, MARGIN + 29, countW, DIM);
            list(g, c, left, MARGIN + 30 + GAP, room, PICTURE_H - 30 - GAP);

            int total = Math.max(1, c.blocks().stream().mapToInt(Block::share).sum()), sum = 0;
            for (Block b : c.blocks()) {
                int from = MARGIN + (WIDTH - 2 * MARGIN) * sum / total,
                        to = MARGIN + (WIDTH - 2 * MARGIN) * (sum += b.share()) / total;
                fill(g, 0xFF000000 | b.rgb(), from, bandY, to - from, BAND);
            }

            int x0 = (WIDTH - CodeStrip.COLUMNS * CELL) / 2;
            fill(g, PAPER, x0 - PLATE, plateY, WIDTH - 2 * (x0 - PLATE), plateH);
            for (int y = 0; y < code.rows(); y++)
                for (int x = 0; x < CodeStrip.COLUMNS; x++)
                    if (code.at(x, y)) fill(g, INK, x0 + x * CELL, plateY + PLATE + y * CELL, CELL, CELL);
            text(g, font(Font.PLAIN, 15), c.hint(), MARGIN, plateY + plateH + 22, WIDTH - 2 * MARGIN, DIM);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void list(Graphics2D g, Content c, int x0, int y0, int width, int height) {
        int columns = c.blocks().size() <= ONE_COLUMN ? 1 : 2, rows = columns == 1 ? ONE_COLUMN : ROWS;
        int shown = c.blocks().size() <= rows * columns ? c.blocks().size() : rows * columns - 1;
        int row = height / rows, face = row - 8, columnW = (width - (columns - 1) * 16) / columns;
        for (int i = 0; i < shown; i++) {
            Block b = c.blocks().get(i);
            int x = x0 + i / rows * (columnW + 16), y = y0 + i % rows * row;
            BufferedImage texture = new BufferedImage(TEXELS, TEXELS, BufferedImage.TYPE_INT_ARGB);
            texture.setRGB(0, 0, TEXELS, TEXELS, b.face(), 0, TEXELS);
            fill(g, LINE, x, y, face, face);
            g.drawImage(texture, x + 1, y + 1, face - 2, face - 2, null);
            String share = b.share() + "%";
            Font small = font(Font.PLAIN, 16);
            int shareW = width(g, small, share);
            text(g, small, share, x + columnW - shareW, y + face / 2 + 6, shareW, DIM);
            text(
                    g,
                    font(Font.PLAIN, columns == 1 ? 20 : 16),
                    b.name(),
                    x + face + 12,
                    y + face / 2 + 7,
                    columnW - face - 12 - shareW - 10,
                    TEXT);
        }
        if (shown < c.blocks().size())
            text(
                    g,
                    font(Font.PLAIN, 16),
                    c.more(),
                    x0 + columnW + 16,
                    y0 + (rows - 1) * row + face / 2 + 6,
                    columnW,
                    DIM);
    }

    public static int hidden(int blocks) {
        return blocks <= 2 * ROWS ? 0 : blocks - 2 * ROWS + 1;
    }

    private static Font font(int style, int size) {
        return new Font(Font.SANS_SERIF, style, size);
    }

    private static int width(Graphics2D g, Font font, String s) {
        return g.getFontMetrics(font).stringWidth(s);
    }

    private static void text(Graphics2D g, Font font, String s, int x, int baseline, int room, int argb) {
        FontMetrics m = g.getFontMetrics(font);
        String shown = s;
        for (int end = s.length();
                end > 0 && m.stringWidth(shown) > room;
                shown = s.substring(0, end).stripTrailing() + "…") end = s.offsetByCodePoints(end, -1);
        g.setFont(font);
        g.setColor(new Color(argb, true));
        g.drawString(shown, x, baseline);
    }

    private static void fill(Graphics2D g, int argb, int x, int y, int w, int h) {
        g.setColor(new Color(argb, true));
        g.fillRect(x, y, w, h);
    }
}
