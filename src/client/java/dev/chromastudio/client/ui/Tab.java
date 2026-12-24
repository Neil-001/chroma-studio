package dev.chromastudio.client.ui;

import dev.chromastudio.client.input.CharacterEvent;
import dev.chromastudio.client.input.KeyEvent;
import dev.chromastudio.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public abstract class Tab {
    public final String id;

    protected Tab(String id) {
        this.id = id;
    }

    public abstract void init(Bounds b);

    public abstract void render(GuiGraphics g, Bounds b, int mouseX, int mouseY, float delta);

    public void renderPinned(GuiGraphics g, Bounds b, float opacity) {}

    public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        return false;
    }

    public boolean mouseReleased(MouseButtonEvent e) {
        return false;
    }

    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return false;
    }

    public boolean mouseScrolled(double x, double y, double h, double v) {
        return false;
    }

    public boolean keyPressed(KeyEvent e) {
        return false;
    }

    public boolean charTyped(CharacterEvent e) {
        return false;
    }

    public boolean dismiss() {
        return false;
    }

    public boolean typing() {
        return false;
    }

    public void tick() {}

    public void closed() {}

    public Component title() {
        return Component.translatable("tab.chromastudio." + id);
    }
}
