package dev.chromastudio.client.ui.tabs;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

final class ImageTexture implements AutoCloseable {
    final Identifier id;
    final NativeImage pixels;
    private final TextureResources gpu;

    ImageTexture(Identifier id, int width, int height) {
        this.id = id;
        pixels = new NativeImage(width, height, true);
        gpu = TextureResources.from2dImage(id::toString, pixels);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(gpu));
    }

    void upload() {
        pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpu.texture());
    }

    @Override
    public void close() {
        Minecraft.getInstance().getTextureManager().release(id);
        gpu.close();
        pixels.close();
    }
}
