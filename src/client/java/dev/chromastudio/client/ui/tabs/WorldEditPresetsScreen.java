package dev.chromastudio.client.ui.tabs;

import dev.chromastudio.client.input.CharacterEvent;
import dev.chromastudio.client.input.KeyEvent;
import dev.chromastudio.client.input.MouseButtonEvent;
import dev.chromastudio.client.ui.Bounds;
import dev.chromastudio.client.ui.DeferredTooltips;
import dev.chromastudio.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class WorldEditPresetsScreen extends Screen {
    private static final class Host extends PanelTab {
        Host() {
            super("worldedit");
        }

        @Override
        protected void layout(Bounds b) {}

        @Override
        protected void draw(GuiGraphics g, Bounds b, int mouseX, int mouseY, float delta) {}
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
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, Theme.WINDOW);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Theme.sync();
        renderBackground(g, mouseX, mouseY, delta);
        host.render(g, host.bounds, mouseX, mouseY, delta);
        DeferredTooltips.draw(g);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return host.mouseClicked(MouseButtonEvent.of(x, y, button), MouseButtonEvent.doubled(x, y, button));
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return host.mouseReleased(MouseButtonEvent.of(x, y, button));
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return host.mouseDragged(MouseButtonEvent.of(x, y, button), dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        return host.mouseScrolled(x, y, h, v);
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        KeyEvent event = new KeyEvent(key, scancode, modifiers);
        return event.isEscape() ? host.dismiss() : host.keyPressed(event);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return host.charTyped(new CharacterEvent(c, modifiers));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
