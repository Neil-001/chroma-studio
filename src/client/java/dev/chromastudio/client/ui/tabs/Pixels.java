package dev.chromastudio.client.ui.tabs;

import dev.chromastudio.client.ChromaStudioClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

final class Pixels implements AutoCloseable {
    private static int next;

    final int width, height;
    private final ImageTexture texture;

    Pixels(int width, int height) {
        this.width = width;
        this.height = height;
        texture = new ImageTexture(
                Identifier.fromNamespaceAndPath(ChromaStudioClient.MOD_ID, "painted/" + next++), width, height);
    }

    void set(int[] argb) {
        for (int i = 0; i < argb.length; i++) texture.pixels.setPixel(i % width, i / width, argb[i]);
        texture.upload();
    }

    void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        g.blit(GuiPipeline.TEXTURED, texture.id, x, y, 0, 0, w, h, width, height, width, height, ARGB.white(opacity));
    }

    @Override
    public void close() {
        texture.close();
    }
}
