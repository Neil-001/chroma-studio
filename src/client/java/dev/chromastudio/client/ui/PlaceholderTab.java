package dev.chromastudio.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

final class PlaceholderTab extends Tab {
    PlaceholderTab(String id) {
        super(id);
    }

    @Override
    public void init(Bounds b) {}

    @Override
    public void render(GuiGraphicsExtractor g, Bounds b, int mouseX, int mouseY, float delta) {
        renderPinned(g, b, 1);
    }

    @Override
    public void renderPinned(GuiGraphicsExtractor g, Bounds b, float opacity) {
        var font = Minecraft.getInstance().font;
        Widgets.centred(
                g,
                title(),
                b.x() + b.w() / 2,
                b.y() + (b.h() - font.lineHeight) / 2,
                ARGB.multiplyAlpha(Theme.DIM, opacity));
    }
}
