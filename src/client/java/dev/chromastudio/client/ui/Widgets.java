package dev.chromastudio.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.chromastudio.client.action.Clipboard;
import dev.chromastudio.client.input.CharacterEvent;
import dev.chromastudio.client.input.KeyEvent;
import dev.chromastudio.client.input.MouseButtonEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class Widgets extends AbstractContainerEventHandler {
    public static final int H = 16;
    private static final int ARROW_SLOT = 9;
    public static final int BAR_W = 3;

    private final List<AbstractWidget> children = new ArrayList<>();
    private final Map<AbstractWidget, Runnable> reverse = new HashMap<>();
    private final Map<AbstractWidget, Consumer<Boolean>> wheel = new HashMap<>();
    private final List<Spinner> spinners = new ArrayList<>();
    private final Map<AbstractWidget, Integer> baseY = new HashMap<>();
    private Bounds viewport;
    private int contentHeight, scroll, rowStep;
    private double wheelRows;
    private boolean draggingBar, wheelNeedsClick;

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    public static int tw(Component text) {
        return font().width(text);
    }

    public static int tw(String text) {
        return font().width(text);
    }

    public static int buttonWidth(Component label) {
        return tw(label) + 10;
    }

    @Override
    public List<AbstractWidget> children() {
        return children;
    }

    public <T extends AbstractWidget> T add(T widget) {
        children.add(widget);
        baseY.put(widget, widget.getY());
        if (viewport != null) widget.setY(widget.getY() - scroll);
        return widget;
    }

    public void onRightClick(AbstractWidget widget, Runnable action) {
        reverse.put(widget, action);
    }

    public void clear() {
        setFocused(null);
        children.clear();
        reverse.clear();
        wheel.clear();
        spinners.clear();
        baseY.clear();
    }

    public Button button(int x, int y, Component label, Runnable action) {
        return button(x, y, buttonWidth(label), label, action);
    }

    public Button button(int x, int y, int w, Component label, Runnable action) {
        return add(
                Button.builder(label, button -> action.run()).bounds(x, y, w, H).build());
    }

    public <T> CycleButton<T> cycler(
            int x,
            int y,
            int w,
            Component label,
            List<T> values,
            T initial,
            Function<T, Component> names,
            Consumer<T> onChange) {
        return cycler(x, y, w, label, values, initial, names, onChange, null);
    }

    public <T> CycleButton<T> cycler(
            int x,
            int y,
            int w,
            Component label,
            List<T> values,
            T initial,
            Function<T, Component> names,
            Consumer<T> onChange,
            Component tip) {
        CycleButton.Builder<T> builder =
                CycleButton.builder(names).withValues(values).withInitialValue(initial);
        if (label == null) builder.displayOnlyValue();
        if (tip != null) {
            Tooltip tooltip = Tooltip.create(tip);
            builder.withTooltip(value -> tooltip);
        }
        CycleButton<T> b = builder.create(
                x, y, w, H, label == null ? Component.empty() : label, (button, v) -> onChange.accept(v));
        Consumer<Boolean> step = forwards -> {
            T to = values.get((values.indexOf(b.getValue()) + (forwards ? 1 : values.size() - 1)) % values.size());
            b.setValue(to);
            onChange.accept(to);
        };
        reverse.put(b, () -> step.accept(false));
        wheel.put(b, step);
        return add(b);
    }

    public CycleButton<Boolean> toggle(
            int x, int y, int w, Component label, boolean initial, Consumer<Boolean> onChange) {
        return toggle(x, y, w, label, initial, onChange, null);
    }

    public CycleButton<Boolean> toggle(
            int x, int y, int w, Component label, boolean initial, Consumer<Boolean> onChange, Component tip) {
        return cycler(x, y, w, label, List.of(true, false), initial, CommonComponents::optionStatus, onChange, tip);
    }

    private record Spinner(EditBox field, Arrow up, Arrow down, double[] value, double min, double max) {}

    public EditBox spin(
            int x,
            int y,
            int w,
            double value,
            double step,
            double min,
            double max,
            boolean integer,
            DoubleConsumer onChange) {
        return spin(x, y, w, value, step, min, max, integer, Double.NaN, onChange);
    }

    public EditBox spin(
            int x,
            int y,
            int w,
            double value,
            double step,
            double min,
            double max,
            boolean integer,
            double blank,
            DoubleConsumer onChange) {
        EditBox f = new EditBox(font(), x, y, w - ARROW_SLOT, H, Component.empty());
        f.setMaxLength(32);
        f.setValue(number(value, integer));
        double[] current = {value};
        f.setResponder(text -> {
            if (!Double.isNaN(blank) && text.isBlank()) {
                current[0] = blank;
                onChange.accept(blank);
                return;
            }
            try {
                double d = Double.parseDouble(text.trim());
                if (!Double.isFinite(d)) return;
                current[0] = Math.max(min, Math.min(max, integer ? Math.rint(d) : d));
                onChange.accept(current[0]);
            } catch (NumberFormatException ignored) {
                return;
            }
        });
        f.setTooltip(Tooltip.create(
                Component.translatable("widget.chromastudio.range", number(min, integer), number(max, integer))));
        add(f);
        int top = H / 2, ax = x + w - ARROW_SLOT + 1;
        Runnable up = () -> f.setValue(number(Math.min(max, current[0] + step), integer));
        Runnable down = () -> f.setValue(number(Math.max(min, current[0] - step), integer));
        spinners.add(new Spinner(
                f,
                add(new Arrow(ax, y, ARROW_SLOT - 1, top, true, up)),
                add(new Arrow(ax, y + top, ARROW_SLOT - 1, H - top, false, down)),
                current,
                min,
                max));
        return f;
    }

    public static String number(double v, boolean integer) {
        if (integer) return String.valueOf(Math.round(v));
        String t = String.format(Locale.ROOT, "%.3f", v);
        return t.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    public EditBox field(int x, int y, int w, String value, Consumer<String> onChange) {
        EditBox f = new EditBox(font(), x, y, w, H, Component.empty()) {
            @Override
            public boolean keyPressed(int key, int scancode, int modifiers) {
                KeyEvent event = new KeyEvent(key, scancode, modifiers);
                if (event.isCopy() || event.isCut()) {
                    String selected = getHighlighted();
                    var refused = Clipboard.copy(selected);
                    refused.ifPresent(Clipboard::toast);
                    if (event.isCut() && refused.isEmpty() && active && !selected.isEmpty()) insertText("");
                    return true;
                }
                return super.keyPressed(key, scancode, modifiers);
            }
        };
        f.setMaxLength(256);
        f.setValue(value);
        f.setResponder(onChange);
        return add(f);
    }

    public EditBox search(int x, int y, int w, Component hint, Consumer<String> onChange) {
        EditBox f = field(x, y, w, "", onChange);
        f.setHint(hint);
        return f;
    }

    public AbstractWidget label(int x, int y, Component text, int colour) {
        return add(new Label(x, y, text, colour));
    }

    public static <T extends AbstractWidget> T disable(T widget, Component why) {
        widget.active = false;
        if (widget instanceof EditBox f) f.setEditable(false);
        widget.setTooltip(Tooltip.create(why));
        return widget;
    }

    public void viewport(Bounds area, int contentHeight) {
        viewport = area;
        this.contentHeight = contentHeight;
        scrollTo(scroll);
    }

    public void wheelNeedsClick() {
        wheelNeedsClick = true;
    }

    public void scrollByRows(int height) {
        rowStep = height;
    }

    private int maxScroll() {
        return viewport == null ? 0 : Math.max(0, contentHeight - viewport.h());
    }

    public int scrolled() {
        return scroll;
    }

    public void scrollTo(int to) {
        if (rowStep > 0) to = Math.round((float) to / rowStep) * rowStep;
        scroll = Math.max(0, Math.min(maxScroll(), to));
        for (AbstractWidget w : children) w.setY(baseY.get(w) - scroll);
    }

    public boolean typing() {
        return getFocused() instanceof EditBox f && f.isFocused() && f.active;
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        for (Spinner sp : spinners) {
            sp.up.active = sp.field.active && sp.value[0] < sp.max - 1e-9;
            sp.down.active = sp.field.active && sp.value[0] > sp.min + 1e-9;
        }
        if (viewport != null) g.enableScissor(viewport.x(), viewport.y(), viewport.right(), viewport.bottom());
        for (AbstractWidget w : children) w.render(g, mouseX, mouseY, delta);
        if (viewport != null) {
            g.disableScissor();
            scrollbar(g, viewport, scroll, maxScroll());
        }
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (viewport != null) {
            if (maxScroll() > 0
                    && event.button() == InputConstants.MOUSE_BUTTON_LEFT
                    && overBar(viewport, event.x(), event.y())) {
                draggingBar = true;
                scrollTo(barScroll(viewport, maxScroll(), event.y()));
                return true;
            }
            if (!viewport.contains(event.x(), event.y())) {
                setFocused(null);
                return false;
            }
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT)
            for (var e : reverse.entrySet()) {
                AbstractWidget w = e.getKey();
                if (w.active && w.visible && w.isMouseOver(event.x(), event.y())) {
                    w.playDownSound(Minecraft.getInstance().getSoundManager());
                    e.getValue().run();
                    return true;
                }
            }
        boolean hit = super.mouseClicked(event.x(), event.y(), event.button());
        if (!hit) setFocused(null);
        return hit;
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingBar) {
            draggingBar = false;
            return true;
        }
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingBar) {
            scrollTo(barScroll(viewport, maxScroll(), event.y()));
            return true;
        }
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return mouseClicked(MouseButtonEvent.of(x, y, button), false);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(MouseButtonEvent.of(x, y, button));
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return mouseDragged(MouseButtonEvent.of(x, y, button), dx, dy);
    }

    public boolean keyPressed(KeyEvent e) {
        return keyPressed(e.key(), e.scancode(), e.modifiers());
    }

    public boolean keyReleased(KeyEvent e) {
        return keyReleased(e.key(), e.scancode(), e.modifiers());
    }

    public boolean charTyped(CharacterEvent e) {
        return charTyped((char) e.codepoint(), e.modifiers());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (v == 0 || viewport != null && !viewport.contains(mx, my)) return false;
        for (Spinner sp : spinners) {
            EditBox f = sp.field;
            if (mx < f.getX() || mx >= sp.up.getRight() || my < f.getY() || my >= f.getBottom()) continue;
            if (wheelNeedsClick && !f.isFocused()) break;
            if (f.active) (v > 0 ? sp.up : sp.down).action.run();
            return true;
        }
        if (!wheelNeedsClick)
            for (var e : wheel.entrySet()) {
                AbstractWidget w = e.getKey();
                if (!w.visible || mx < w.getX() || mx >= w.getRight() || my < w.getY() || my >= w.getBottom()) continue;
                if (w.active) e.getValue().accept(v < 0);
                return true;
            }
        if (viewport == null) return super.mouseScrolled(mx, my, h, v);
        if (rowStep == 0) {
            scrollTo(scroll - (int) Math.round(v * 20));
            return true;
        }
        wheelRows += v;
        int rows = (int) wheelRows;
        wheelRows -= rows;
        scrollTo(scroll - rows * rowStep);
        return true;
    }

    private static final class Arrow extends AbstractButton {
        private final boolean up;
        private final Runnable action;

        Arrow(int x, int y, int w, int h, boolean up, Runnable action) {
            super(
                    x,
                    y,
                    w,
                    h,
                    Component.translatable(up ? "widget.chromastudio.increase" : "widget.chromastudio.decrease"));
            this.up = up;
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY();
            g.fill(
                    x,
                    y,
                    x + width,
                    y + height,
                    !active ? Theme.CONTROL_OFF : isHovered() ? Theme.CONTROL_HOVER : Theme.CONTROL);
            int c = active ? Theme.TEXT : Theme.GREYED, cx = x + width / 2, cy = y + height / 2;
            for (int r = 0; r < 3; r++) {
                int half = up ? r : 2 - r, yy = cy - 1 + r - (up ? 1 : 0);
                g.fill(cx - half, yy, cx + half + 1, yy + 1, c);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput builder) {
            defaultButtonNarrationText(builder);
        }
    }

    private static final class Label extends AbstractWidget {
        private final int colour;

        Label(int x, int y, Component text, int colour) {
            super(x, y, tw(text), 9, text);
            this.colour = colour;
            active = false;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.drawString(font(), getMessage(), getX(), getY(), colour, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput builder) {}
    }

    private static boolean overBar(Bounds area, double mx, double my) {
        return mx >= area.right() - BAR_W - 2 && mx < area.right() && my >= area.y() && my < area.bottom();
    }

    private static int barLength(Bounds area, int max) {
        return Math.max(10, (int) ((long) area.h() * area.h() / (max + area.h())));
    }

    private static int barScroll(Bounds area, int max, double my) {
        int bar = barLength(area, max), track = area.h() - bar;
        return track <= 0 ? 0 : (int) Math.round((my - area.y() - bar / 2.0) * max / track);
    }

    private static void scrollbar(GuiGraphics g, Bounds area, int scroll, int max) {
        if (max <= 0) return;
        int bar = barLength(area, max), by = area.y() + (int) ((long) (area.h() - bar) * scroll / max);
        g.fill(area.right() - BAR_W, by, area.right() - 1, by + bar, Theme.veil(0x80));
    }

    public static final class ScrollList {
        public interface Row {
            void render(GuiGraphics g, int index, int x, int y, int w, int h, boolean hovered);
        }

        public Bounds area;
        private final int rowHeight;
        private final IntSupplier count;
        private int scroll;
        private boolean draggingBar;

        public ScrollList(Bounds area, int rowHeight, IntSupplier count) {
            this.area = area;
            this.rowHeight = rowHeight;
            this.count = count;
        }

        private int max() {
            return Math.max(0, count.getAsInt() * rowHeight - area.h());
        }

        public void render(GuiGraphics g, int mouseX, int mouseY, Row row) {
            scroll = Math.min(scroll, max());
            int w = area.w() - (max() > 0 ? BAR_W + 2 : 0);
            int hovered = g.containsPointInScissor(mouseX, mouseY) ? rowAt(mouseX, mouseY) : -1;
            g.enableScissor(area.x(), area.y(), area.right(), area.bottom());
            for (int i = scroll / rowHeight; i < count.getAsInt(); i++) {
                int y = area.y() + i * rowHeight - scroll;
                if (y >= area.bottom()) break;
                row.render(g, i, area.x(), y, w, rowHeight, i == hovered);
            }
            g.disableScissor();
            scrollbar(g, area, scroll, max());
        }

        public int rowAt(double mx, double my) {
            if (!area.contains(mx, my) || max() > 0 && overBar(area, mx, my)) return -1;
            int i = (int) ((my - area.y() + scroll) / rowHeight);
            return i < count.getAsInt() ? i : -1;
        }

        public void reveal(int index) {
            int top = index * rowHeight;
            scroll = Math.max(0, Math.min(max(), Math.max(Math.min(scroll, top), top + rowHeight - area.h())));
        }

        public boolean mouseScrolled(double mx, double my, double v) {
            if (!area.contains(mx, my)) return false;
            scroll = Math.max(0, Math.min(max(), scroll - (int) Math.round(v * rowHeight)));
            return true;
        }

        public boolean mouseClicked(MouseButtonEvent event) {
            if (max() <= 0
                    || event.button() != InputConstants.MOUSE_BUTTON_LEFT
                    || !overBar(area, event.x(), event.y())) return false;
            draggingBar = true;
            scroll = Math.max(0, Math.min(max(), barScroll(area, max(), event.y())));
            return true;
        }

        public boolean mouseDragged(MouseButtonEvent event) {
            if (!draggingBar) return false;
            scroll = Math.max(0, Math.min(max(), barScroll(area, max(), event.y())));
            return true;
        }

        public boolean mouseReleased() {
            boolean was = draggingBar;
            draggingBar = false;
            return was;
        }
    }

    public static void centred(GuiGraphics g, Component text, int x, int y, int colour) {
        g.drawString(font(), text, x - tw(text) / 2, y, colour, Theme.shadowed());
    }

    public static void swatch(GuiGraphics g, int x, int y, int w, int h, int rgb) {
        g.fill(x, y, x + w, y + h, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000 | rgb);
    }

    public static void blockIcon(GuiGraphics g, Block block, int x, int y) {
        blockIcon(g, new ItemStack(block), x, y);
    }

    public static void blockIcon(GuiGraphics g, ItemStack stack, int x, int y) {
        if (!stack.isEmpty()) g.renderFakeItem(stack, x, y);
    }
}
