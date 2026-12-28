package dev.chromastudio.client.ui.tabs;

import dev.chromastudio.client.ui.Bounds;
import dev.chromastudio.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class WorldEditPresetsScreen extends Screen {
    private static final class Host extends PanelTab {
        Host() {
            super("worldedit");
        }

        @Override
        protected void layout(Bounds b) {}

        @Override
        protected void draw(GuiGraphicsExtractor g, Bounds b, int mouseX, int mouseY, float delta) {}
    }

    private final Screen parent;
    private final Host host = new Host();

    public WorldEditPresetsScreen(Screen parent) {
        super(Component.translatable("settings.chromastudio.worldEditPresets"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Theme.sync();
        boolean first = host.bounds == null;
        host.init(new Bounds(0, 0, width, height));
        if (first) host.open(WorldEditDialog.presets());
    }

    @Override
    public void tick() {
        host.tick();
        if (!host.dialogOpen()) onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, Theme.WINDOW);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Theme.sync();
        host.render(g, host.bounds, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        return host.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return host.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return host.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        return host.mouseScrolled(x, y, h, v);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return event.isEscape() ? host.dismiss() : host.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return host.charTyped(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
