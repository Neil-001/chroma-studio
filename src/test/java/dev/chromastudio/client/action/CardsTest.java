package dev.chromastudio.client.action;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CardsTest {
    @TempDir
    Path dir;

    @Test
    void savingNeverReplacesAPicture() throws IOException {
        BufferedImage card = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Path folder = dir.resolve("screenshots"), first = Cards.save(card, folder, "chroma-castle-palette");
        Files.writeString(folder.resolve("chroma-castle-palette-2.png"), "someone else's");
        byte[] before = Files.readAllBytes(first);
        assertEquals(folder.resolve("chroma-castle-palette-3.png"), Cards.save(card, folder, "chroma-castle-palette"));
        assertArrayEquals(before, Files.readAllBytes(first));
        assertNull(Cards.read(first), "a plain picture holds no palette");
        assertThrows(IOException.class, () -> Cards.read(folder.resolve("chroma-castle-palette-2.png")));
    }

    @Test
    void aHugePictureIsRefusedBeforeItIsRead() throws IOException {
        Path file = dir.resolve("huge.png");
        ImageIO.write(new BufferedImage(5000, 5000, BufferedImage.TYPE_BYTE_BINARY), "png", file.toFile());
        assertThrows(Cards.TooBigException.class, () -> Cards.read(file));
    }

    @Test
    void picturesAreToldFromPalettes() {
        assertTrue(Cards.isPicture("C:\\cards\\Castle.PNG"));
        assertTrue(Cards.isPicture("/home/me/card.webp"));
        assertFalse(Cards.isPicture("castle.json"));
    }
}
