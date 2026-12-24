package dev.chromastudio.client.action;

import dev.chromastudio.client.ChromaStudioClient;
import dev.chromastudio.client.PaletteStore;
import dev.chromastudio.client.export.HouseBuild;
import dev.chromastudio.client.export.SchematicExporter;
import dev.chromastudio.client.index.BlockPainter;
import dev.chromastudio.core.card.PaletteCard;
import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Scale;
import dev.chromastudio.core.color.TextureStats;
import dev.chromastudio.core.export.Arrangement;
import dev.chromastudio.core.export.House;
import dev.chromastudio.core.export.Layout;
import dev.chromastudio.core.export.LayoutOptions;
import dev.chromastudio.core.palette.Palette;
import dev.chromastudio.core.palette.PaletteEntry;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class Cards {
    private Cards() {}

    private static final double YAW = -28, PITCH = 20, WALL_YAW = -12, WALL_PITCH = 6;
    private static final int UNKNOWN = 0xFF2A2E35, MOST_PIXELS = 16_000_000;

    public static final class TooBigException extends IOException {
        private static final long serialVersionUID = 1L;
    }

    public static Optional<BufferedImage> draw(Palette p, int[] shares) {
        PaletteBlocks.keepColours(p);
        List<PaletteCard.Block> blocks = new ArrayList<>();
        for (int i = 0; i < p.entries.size(); i++) {
            PaletteEntry e = p.entries.get(i);
            TextureStats look = PaletteBlocks.stats(e);
            Color colour = look == null ? PaletteBlocks.shownColour(p, e) : look.mean(Scale.T1);
            int[] face = look == null ? new int[PaletteCard.TEXELS * PaletteCard.TEXELS] : look.pixels(Scale.T16);
            if (look == null) Arrays.fill(face, colour == null ? UNKNOWN : 0xFF000000 | colour.rgb());
            blocks.add(new PaletteCard.Block(
                    face,
                    colour == null ? UNKNOWN & 0xFFFFFF : colour.rgb(),
                    PaletteBlocks.name(e).getString(),
                    shares[i]));
        }
        blocks.sort((a, b) -> Integer.compare(b.share(), a.share()));
        return PaletteCard.draw(
                p,
                new PaletteCard.Content(
                        PaletteStore.get().shownName(p),
                        tr("palettes.chromastudio.count", p.entries.size()),
                        tr("palettes.chromastudio.card.more", PaletteCard.hidden(p.entries.size())),
                        tr("palettes.chromastudio.card.hint"),
                        picture(p),
                        blocks));
    }

    private static int[] picture(Palette p) {
        HouseBuild house = new HouseBuild(p, 0);
        if (!house.empty())
            return BlockPainter.paint(
                    house.cells(),
                    House.WIDTH,
                    House.DEPTH,
                    YAW,
                    PITCH,
                    PaletteCard.PICTURE_W,
                    PaletteCard.PICTURE_H,
                    PaletteBlocks.tint());
        List<PaletteEntry> kept =
                p.entries.stream().filter(e -> PaletteBlocks.state(e) != null).toList();
        if (kept.isEmpty()) return new int[PaletteCard.PICTURE_W * PaletteCard.PICTURE_H];
        Arrangement a = Arrangement.of(
                kept.stream().map(PaletteEntry::weight).toList(), LayoutOptions.of(Layout.NOISE_CLUSTERS));
        BlockState[] cells = new BlockState[a.sizeX() * a.sizeY()];
        for (int i = 0; i < cells.length; i++)
            cells[i] = PaletteBlocks.state(kept.get(a.at(i % a.sizeX(), i / a.sizeX(), 0)));
        return BlockPainter.paint(
                cells,
                a.sizeX(),
                1,
                WALL_YAW,
                WALL_PITCH,
                PaletteCard.PICTURE_W,
                PaletteCard.PICTURE_H,
                PaletteBlocks.tint());
    }

    public static Path folder() {
        return ChromaStudioClient.platform.gameDir().resolve("screenshots");
    }

    public static Path save(BufferedImage card, Palette p) throws IOException {
        return save(card, folder(), SchematicExporter.fileBase(p) + "-palette");
    }

    static Path save(BufferedImage card, Path folder, String base) throws IOException {
        Files.createDirectories(folder);
        Path file = null;
        for (int n = 1; file == null; n++) file = write(card, folder.resolve(base + (n == 1 ? "" : "-" + n) + ".png"));
        return file;
    }

    private static @Nullable Path write(BufferedImage card, Path file) throws IOException {
        try (OutputStream out = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            if (!ImageIO.write(card, "png", out)) throw new IOException("This game can't write PNG pictures");
            return file;
        } catch (FileAlreadyExistsException ignored) {
            return null;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }

    public static boolean isPicture(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png")
                || lower.endsWith(".jpg")
                || lower.endsWith(".jpeg")
                || lower.endsWith(".webp")
                || lower.endsWith(".gif")
                || lower.endsWith(".bmp");
    }

    public static @Nullable Palette read(Path file) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = in == null ? Collections.emptyIterator() : ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException(file.getFileName() + " isn't a picture this game can read");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MOST_PIXELS) throw new TooBigException();
                return PaletteCard.read(reader.read(0)).orElse(null);
            } finally {
                reader.dispose();
            }
        }
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }
}
