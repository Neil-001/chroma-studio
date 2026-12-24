package dev.chromastudio.core.card;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.core.palette.Palette;
import dev.chromastudio.core.palette.PaletteEntry;
import dev.chromastudio.core.palette.ShareString;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import org.junit.jupiter.api.Test;

class PaletteCardTest {
    private static final String MEDIEVAL =
            "chroma1:cobblestone*5,stone_bricks*4,mossy_cobblestone,cracked_stone_bricks*2,spruce_planks*4,dark_oak_log*2,stripped_spruce_log,white_terracotta*3,deepslate_tiles,glass/Medieval";

    private static BufferedImage card(Palette p) {
        Random random = new Random(3);
        int[] noise = new int[PaletteCard.PICTURE_W * PaletteCard.PICTURE_H];
        for (int i = 0; i < noise.length; i++) noise[i] = 0xFF000000 | random.nextInt(0x1000000);
        List<PaletteCard.Block> blocks = new ArrayList<>();
        for (PaletteEntry e : p.entries) {
            int[] face = new int[256];
            Arrays.setAll(face, i -> (i + i / 16) % 2 == 0 ? 0xFF000000 : 0xFFFFFFFF);
            blocks.add(new PaletteCard.Block(face, random.nextInt(0x1000000), e.blockId(), 5));
        }
        return PaletteCard.draw(
                        p,
                        new PaletteCard.Content(
                                p.name, "10 blocks", "and 3 more", "Import this picture", noise, blocks))
                .orElseThrow();
    }

    private static BufferedImage scaled(BufferedImage in, double scale) {
        int w = (int) Math.round(in.getWidth() * scale), h = (int) Math.round(in.getHeight() * scale);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(in, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static BufferedImage jpeg(BufferedImage in, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (var out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(in, null, null), param);
        }
        writer.dispose();
        return ImageIO.read(new ByteArrayInputStream(bytes.toByteArray()));
    }

    private static BufferedImage inside(BufferedImage in, int margin) {
        BufferedImage out = new BufferedImage(
                in.getWidth() + 2 * margin + 13, in.getHeight() + 2 * margin, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(java.awt.Color.LIGHT_GRAY);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(in, margin + 13, margin, null);
        g.dispose();
        return out;
    }

    private static void reads(Palette p, BufferedImage image, String what) {
        Optional<Palette> read = PaletteCard.read(image);
        assertTrue(read.isPresent(), what);
        assertEquals(ShareString.encode(p), ShareString.encode(read.get()), what);
        assertEquals(p.house, read.get().house, what);
        assertEquals(p.colours, read.get().colours, what);
    }

    @Test
    void aCardSurvivesWhatChatAppsDoToPictures() throws IOException {
        Palette p = ShareString.decode(MEDIEVAL);
        p.house.put("roof", "minecraft:spruce_planks");
        for (int i = 0; i < 9; i++) p.colours.put(p.entries.get(i).idWithProperties(), 0x1A2B3 * i);
        BufferedImage card = card(p);
        reads(p, card, "as saved");
        for (float quality : new float[] {0.9f, 0.6f, 0.4f}) reads(p, jpeg(card, quality), "JPEG at " + quality);
        for (double scale : new double[] {2, 1.33, 0.9, 0.7, 0.5}) reads(p, scaled(card, scale), "scaled to " + scale);
        reads(p, jpeg(scaled(card, 0.6), 0.6f), "shrunk, then JPEG");
        reads(p, inside(scaled(card, 0.8), 90), "a screenshot of the card in a page");
    }

    @Test
    void otherPicturesAndRuinedCardsGiveNothing() {
        BufferedImage card = card(ShareString.decode(MEDIEVAL));
        assertFalse(PaletteCard.read(scaled(card, 0.15)).isPresent());
        BufferedImage cut = card.getSubimage(0, 0, card.getWidth(), card.getHeight() - 100);
        assertFalse(PaletteCard.read(cut).isPresent());
        assertFalse(PaletteCard.read(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB))
                .isPresent());
        Graphics2D g = card.createGraphics();
        g.fillRect(100, card.getHeight() - 90, 160, 30);
        g.fillRect(600, 0, 40, card.getHeight());
        g.dispose();
        assertTrue(PaletteCard.read(card).isPresent(), "a patch over the code is repaired");
    }

    @Test
    void aPictureFullOfCornerMarksIsGivenUpOn() {
        BufferedImage image = new BufferedImage(3000, 3000, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 3000; y++)
            for (int x = 0; x < 3000; x++) {
                int column = x / 2 % 8, row = y / 2 % 8, ring = Math.max(Math.abs(column - 3), Math.abs(row - 3));
                image.setRGB(x, y, column < 7 && row < 7 && ring != 2 ? 0 : 0xFFFFFF);
            }
        assertFalse(assertTimeout(Duration.ofSeconds(8), () -> PaletteCard.read(image))
                .isPresent());
    }

    @Test
    void longPalettesGetATallerCodeUntilTheyNoLongerFit() {
        Palette p = new Palette("Everything");
        for (int i = 0; i < 40; i++)
            p.entries.add(new PaletteEntry("mod" + i + ":block_" + Integer.toHexString(i * 7919 * 31), "", i + 1));
        reads(p, card(p), "40 blocks");
        Random random = new Random(1);
        while (p.entries.size() < 400)
            p.entries.add(new PaletteEntry("mod:" + Long.toString(random.nextLong(Long.MAX_VALUE), 36), ""));
        assertTrue(CodeStrip.encode(CardText.pack(p)).isEmpty());
    }

    @Test
    void textIsPackedTightlyAndDamagedTextIsRefused() {
        Palette p = ShareString.decode(MEDIEVAL);
        byte[] packed = CardText.pack(p);
        assertTrue(packed.length < MEDIEVAL.length() * 0.6, packed.length + " bytes");
        assertFalse(CardText.unpack(new byte[] {1, 2, 3}).isPresent());
        assertFalse(CardText.unpack(new byte[0]).isPresent());
    }

    @Test
    void wrongBytesAreRepairedUpToHalfTheParity() {
        Random random = new Random(5);
        for (int run = 0; run < 200; run++) {
            byte[] data = new byte[1 + random.nextInt(200)];
            random.nextBytes(data);
            int parity = 2 + 2 * random.nextInt(20);
            byte[] word = Arrays.copyOf(data, data.length + parity);
            System.arraycopy(ReedSolomon.parity(data, parity), 0, word, data.length, parity);
            byte[] sent = word.clone();
            for (int i = 0; i < parity / 2; i++) word[random.nextInt(word.length)] = (byte) random.nextInt(256);
            assertTrue(ReedSolomon.repair(word, parity));
            assertArrayEquals(sent, word);
        }
    }
}
