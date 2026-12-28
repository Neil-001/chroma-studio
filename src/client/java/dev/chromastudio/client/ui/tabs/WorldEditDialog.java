package dev.chromastudio.client.ui.tabs;

import static dev.chromastudio.client.ui.tabs.PaletteDialogs.tr;

import com.mojang.blaze3d.platform.InputConstants;
import dev.chromastudio.client.ChromaStudioClient;
import dev.chromastudio.client.WorldEditPresetStore;
import dev.chromastudio.client.action.Clipboard;
import dev.chromastudio.client.ui.Bounds;
import dev.chromastudio.client.ui.Theme;
import dev.chromastudio.client.ui.Widgets;
import dev.chromastudio.core.palette.Palette;
import dev.chromastudio.core.palette.PaletteEntry;
import dev.chromastudio.core.palette.WorldEditPattern;
import dev.chromastudio.core.palette.WorldEditPreset;
import dev.chromastudio.core.ui.Reorder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

final class WorldEditDialog extends Dialog {
    static final int WIDTH = 320, COLUMNS = 5;
    private static final int LINE = 10, INDENT = 6, VISIBLE_ROWS = 2, DRAG_FROM = 3;

    private static @Nullable WorldEditPreset chosen = WorldEditPreset.DEFAULTS.getFirst();
    private static String before = WorldEditPreset.DEFAULTS.getFirst().before(), after = "", from = "";
    private static String customBefore = "//", customAfter = "";

    private final Palette palette;
    private final boolean example;
    private final Widgets strip = new Widgets();
    private final List<Chip> chips = new ArrayList<>();
    private Bounds stripArea, patternArea;
    private int pitch;
    private int pressed = -1;
    private double pressedX, pressedY, dragX, dragY;
    private boolean dragging, reveal = true;
    private EditBox commandField;
    private Button save;
    private @Nullable Button update, copy, send;
    private int noteX;
    private List<List<WorldEditPattern.Piece>> scrolled = List.of();
    private final Widgets.ScrollList scroller =
            new Widgets.ScrollList(new Bounds(0, 0, 0, 0), LINE, () -> scrolled.size());
    private @Nullable Component note;
    private int noteColour;

    WorldEditDialog(Palette palette) {
        this(tr("palettes.chromastudio.worldedit.title"), palette, false);
    }

    private WorldEditDialog(Component title, Palette palette, boolean example) {
        super(title, WIDTH, height(palette));
        this.palette = palette;
        this.example = example;
    }

    static WorldEditDialog presets() {
        Palette palette = new Palette("");
        palette.entries.add(new PaletteEntry("minecraft:stone", "", 7));
        palette.entries.add(new PaletteEntry("minecraft:andesite", "", 3));
        return new WorldEditDialog(tr("settings.chromastudio.worldEditPresets"), palette, true);
    }

    private static int height(Palette palette) {
        String longest = WorldEditPreset.REPLACE.before() + " " + (from.isBlank() ? "stone,andesite" : from);
        int lines =
                wrap(WorldEditPattern.pieces(longest, palette, ""), WIDTH - 16).size() + 1;
        return TITLE_H
                + 7
                + 2 * PanelTab.ROW
                + LINE
                + Math.clamp(lines, 2, 8) * LINE
                + 6
                + 2 * PanelTab.GAP
                + Widgets.H;
    }

    private static List<WorldEditPreset> presetList() {
        return WorldEditPresetStore.get().all();
    }

    private static int rows() {
        return presetList().size() / COLUMNS + 1;
    }

    @Override
    protected int height() {
        return super.height() + Math.min(VISIBLE_ROWS, rows()) * PanelTab.ROW;
    }

    private static boolean replacing() {
        return WorldEditPreset.REPLACE.equals(chosen);
    }

    private static WorldEditPreset draft(String name) {
        return new WorldEditPreset(name, replacing() ? before + " " + from.strip() : before, after);
    }

    private static @Nullable Component problem() {
        if (replacing() && from.isBlank()) return tr("palettes.chromastudio.worldedit.from.needed");
        if (!WorldEditPreset.isCommand(before)) return tr("palettes.chromastudio.worldedit.command.needed");
        return null;
    }

    private @Nullable List<WorldEditPattern.Piece> pieces() {
        if (problem() != null) return null;
        WorldEditPreset draft = draft("");
        return WorldEditPattern.pieces(draft.before(), palette, draft.after());
    }

    private @Nullable String command() {
        List<WorldEditPattern.Piece> pieces = pieces();
        return pieces == null ? null : WorldEditPattern.text(pieces);
    }

    private void note(Component text, int colour) {
        note = text;
        noteColour = colour;
    }

    private void choose(@Nullable WorldEditPreset preset) {
        chosen = preset;
        before = preset == null ? customBefore : preset.before();
        after = preset == null ? customAfter : preset.after();
        note = null;
    }

    private void keep(List<WorldEditPreset> presets, @Nullable Component done) {
        note = null;
        if (!WorldEditPresetStore.get().set(presets))
            note(tr("palettes.chromastudio.worldedit.preset.failed"), Theme.BAD);
        else if (done != null) note(done, Theme.GOOD);
    }

    void store(@Nullable WorldEditPreset old, WorldEditPreset made, boolean select) {
        List<WorldEditPreset> all = new ArrayList<>(presetList());
        if (old == null) all.add(made);
        else all.set(all.indexOf(old), made);
        if (select) {
            if (chosen == null) {
                customBefore = "//";
                customAfter = "";
            }
            choose(made);
            reveal = true;
        } else if (old != null && old.equals(chosen)) chosen = made;
        keep(all, tr("palettes.chromastudio.worldedit.preset.saved", made.name()));
    }

    private void remove(WorldEditPreset preset) {
        List<WorldEditPreset> all = new ArrayList<>(presetList());
        all.remove(preset);
        if (preset.equals(chosen)) choose(null);
        keep(
                all,
                tr(
                        preset.isBuiltIn()
                                ? "palettes.chromastudio.worldedit.builtin.removed"
                                : "palettes.chromastudio.worldedit.preset.deleted",
                        preset.name()));
    }

    void confirmDelete(WorldEditPreset preset, Runnable back) {
        tab.open(new PaletteDialogs.Confirm(
                tr("palettes.chromastudio.worldedit.preset.delete.title"),
                tr("palettes.chromastudio.worldedit.preset.delete.question"),
                preset.name(),
                List.of(new PaletteDialogs.Confirm.Row(
                        null, null, Component.literal(PanelTab.fit(preset.template(placeholder()), 220)))),
                tr("palettes.chromastudio.delete"),
                () -> {
                    remove(preset);
                    tab.open(this);
                },
                back));
    }

    static String placeholder() {
        return tr("palettes.chromastudio.worldedit.pattern").getString();
    }

    @Override
    protected void build(Bounds in) {
        if (chosen != null && !presetList().contains(chosen)) choose(null);
        int y = in.y() + buildStrip(in);
        int buttonY = in.bottom() - Widgets.H;
        buildPresetButtons(in, buttonY - PanelTab.ROW);
        if (example) buildManageButtons(in, buttonY);
        else buildCommandButtons(in, buttonY);
        if (replacing()) {
            patternArea = null;
            int x = in.x() + PaletteDialogs.labelWidth("palettes.chromastudio.worldedit.from");
            commandField =
                    field(x, y, in.right() - x, "palettes.chromastudio.worldedit.from.hint", from, s -> from = s);
        } else {
            int patternW = Widgets.tw(placeholder()) + 8, room = in.w() - patternW - 2 * PanelTab.GAP;
            int beforeW = room * 3 / 5;
            commandField = field(in.x(), y, beforeW, "palettes.chromastudio.worldedit.before", before, s -> {
                before = s;
                if (chosen == null) customBefore = s;
            });
            patternArea = new Bounds(in.x() + beforeW + PanelTab.GAP, y, patternW, Widgets.H);
            int afterX = patternArea.right() + PanelTab.GAP;
            field(afterX, y, in.right() - afterX, "palettes.chromastudio.worldedit.after", after, s -> {
                after = s;
                if (chosen == null) customAfter = s;
            });
        }
        enable();
    }

    private EditBox field(int x, int y, int w, String hint, String value, Consumer<String> typed) {
        EditBox field = widgets.search(
                x,
                y,
                w,
                Component.literal(PanelTab.fit(tr(hint).getString(), w - 8)).withColor(Theme.TIP_DIM),
                _ -> {});
        field.setValue(value);
        field.moveCursorToStart(false);
        field.setResponder(s -> {
            note = null;
            typed.accept(s);
            enable();
        });
        return field;
    }

    private int buildStrip(Bounds in) {
        List<WorldEditPreset> presets = presetList();
        int rows = rows(), columns = Math.min(COLUMNS, presets.size() + 1);
        boolean scrolls = rows > VISIBLE_ROWS;
        int w = in.w() - (scrolls ? Widgets.BAR_W + 3 : 0);
        pitch = (w + PanelTab.GAP) / columns;
        strip.clear();
        strip.scrollByRows(PanelTab.ROW);
        chips.clear();
        for (int i = 0; i <= presets.size(); i++) {
            WorldEditPreset preset = i < presets.size() ? presets.get(i) : null;
            int column = i % columns, x = in.x() + column * pitch;
            int right = column == columns - 1 ? in.x() + w : x + pitch - PanelTab.GAP;
            Component name =
                    preset == null ? tr("palettes.chromastudio.worldedit.custom") : Component.literal(preset.name());
            String shown = PanelTab.fit(name.getString(), right - x - 6);
            Chip chip = strip.add(new Chip(
                    x,
                    in.y() + i / columns * PanelTab.ROW,
                    Component.literal(shown),
                    () -> preset == null ? chosen == null : preset.equals(chosen),
                    () -> select(preset)));
            chip.setWidth(right - x);
            if (preset == null) continue;
            chips.add(chip);
            chip.setTooltip(Tooltip.create(chipTip(preset, !shown.equals(preset.name()))));
            strip.onRightClick(chip, () -> {
                if (preset.isBuiltIn()) {
                    remove(preset);
                    refresh();
                } else tab.open(new WorldEditPresetDialog(this, preset, preset));
            });
        }
        int visible = Math.min(VISIBLE_ROWS, rows) * PanelTab.ROW;
        stripArea = new Bounds(in.x(), in.y(), in.w(), visible - PanelTab.GAP);
        strip.viewport(stripArea, rows * PanelTab.ROW - PanelTab.GAP);
        if (reveal) {
            int at = chosen == null ? presets.size() : presets.indexOf(chosen), top = at / columns * PanelTab.ROW;
            strip.scrollTo(Math.clamp(strip.scrolled(), top + PanelTab.ROW - visible, top));
            reveal = false;
        }
        return visible;
    }

    private static Component chipTip(WorldEditPreset preset, boolean clipped) {
        Component hint = tr(
                preset.isBuiltIn()
                        ? "palettes.chromastudio.worldedit.builtin.tip"
                        : "palettes.chromastudio.worldedit.preset.tip");
        if (preset.isBuiltIn() && !clipped) return hint;
        MutableComponent tip = Component.empty();
        if (clipped) tip.append(preset.name()).append("\n");
        if (!preset.isBuiltIn()) tip.append(preset.template(placeholder())).append("\n");
        return tip.append(hint.copy().withColor(Theme.TIP_DIM));
    }

    private void select(@Nullable WorldEditPreset preset) {
        if (preset == null ? chosen == null : preset.equals(chosen)) return;
        choose(preset);
        refresh();
        if (preset != null && !replacing()) return;
        widgets.setFocused(commandField);
        commandField.moveCursorToEnd(false);
    }

    private void buildPresetButtons(Bounds in, int y) {
        Component saveLabel = tr("palettes.chromastudio.worldedit.preset.save"),
                updateLabel = tr("palettes.chromastudio.worldedit.preset.update");
        save = widgets.button(in.x(), y, saveLabel, () -> {
            WorldEditPreset draft = draft("");
            String name = WorldEditPreset.suggestName(draft.before(), draft.after());
            tab.open(new WorldEditPresetDialog(this, null, draft(name)));
        });
        noteX = save.getRight() + PanelTab.GAP;
        update = null;
        WorldEditPreset preset = chosen;
        if (preset == null || preset.isBuiltIn()) return;
        update = widgets.button(noteX, y, updateLabel, () -> {
            store(preset, draft(preset.name()), true);
            refresh();
        });
        noteX = update.getRight() + PanelTab.GAP;
    }

    private void buildCommandButtons(Bounds in, int y) {
        Component copyLabel = tr("palettes.chromastudio.worldedit.copy"),
                sendLabel = tr("palettes.chromastudio.worldedit.send");
        widgets.button(
                in.x(),
                y,
                tr("palettes.chromastudio.worldedit.pattern.copy"),
                () -> copy(WorldEditPattern.of(palette), "palettes.chromastudio.worldedit.pattern.copied"));
        int sendX = in.right() - Widgets.buttonWidth(sendLabel);
        send = widgets.button(sendX, y, sendLabel, () -> {
            ChromaStudioClient.platform.sendChatCommand(command().substring(1));
            note(tr("palettes.chromastudio.worldedit.sent"), Theme.GOOD);
        });
        copy = widgets.button(
                sendX - PanelTab.GAP - Widgets.buttonWidth(copyLabel),
                y,
                copyLabel,
                () -> copy(command(), "palettes.chromastudio.worldedit.copied"));
    }

    private void copy(String text, String done) {
        Clipboard.copy(text).ifPresentOrElse(why -> note(why, Theme.BAD), () -> note(tr(done), Theme.GOOD));
    }

    private void buildManageButtons(Bounds in, int y) {
        Component done = tr("gui.done");
        Button builtIn = widgets.button(
                in.x(), y, tr("palettes.chromastudio.worldedit.builtin"), () -> tab.open(new BuiltIn(this)));
        Button reset = widgets.button(
                builtIn.getRight() + PanelTab.GAP,
                y,
                tr("palettes.chromastudio.worldedit.reset"),
                () -> tab.open(new PaletteDialogs.Confirm(
                        tr("palettes.chromastudio.worldedit.reset.title"),
                        tr("palettes.chromastudio.worldedit.reset.question"),
                        tr("settings.chromastudio.worldEditPresets").getString(),
                        List.of(),
                        tr("palettes.chromastudio.worldedit.reset.confirm"),
                        () -> {
                            keep(WorldEditPreset.DEFAULTS, tr("palettes.chromastudio.worldedit.reset.done"));
                            tab.open(this);
                        },
                        () -> tab.open(this))));
        if (presetList().equals(WorldEditPreset.DEFAULTS))
            Widgets.disable(reset, tr("palettes.chromastudio.worldedit.reset.none"));
        widgets.button(in.right() - Widgets.buttonWidth(done), y, done, this::close);
    }

    private void enable() {
        Component problem = problem();
        WorldEditPreset draft = draft("");
        boolean known = presetList().stream().anyMatch(draft::sameCommand);
        able(save, problem != null ? problem : known ? tr("palettes.chromastudio.worldedit.preset.known") : null);
        if (update != null)
            able(
                    update,
                    problem != null
                            ? problem
                            : draft.sameCommand(chosen)
                                    ? tr("palettes.chromastudio.worldedit.preset.unchanged")
                                    : null);
        if (example) return;
        able(copy, problem);
        able(
                send,
                problem != null
                        ? problem
                        : Minecraft.getInstance().player == null ? tr("palettes.chromastudio.no_world") : null);
        if (send.active) send.setTooltip(Tooltip.create(tr("palettes.chromastudio.worldedit.send.tip")));
    }

    private static void able(Button button, @Nullable Component why) {
        button.active = why == null;
        button.setTooltip(why == null ? null : Tooltip.create(why));
    }

    @Override
    protected void draw(GuiGraphicsExtractor g, Bounds in, int mouseX, int mouseY) {
        boolean overStrip = !dragging && stripArea.contains(mouseX, mouseY);
        strip.render(g, overStrip ? mouseX : -1, overStrip ? mouseY : -1, g.partialTicks());
        if (dragging) drawDrag(g);
        int fieldY = commandField.getY();
        if (patternArea == null)
            g.text(PanelTab.font(), tr("palettes.chromastudio.worldedit.from"), in.x(), fieldY + 4, Theme.SOFT, false);
        else {
            g.fill(patternArea.x(), fieldY, patternArea.right(), patternArea.bottom(), Theme.WELL);
            g.text(PanelTab.font(), placeholder(), patternArea.x() + 4, fieldY + 4, Theme.ACCENT, false);
        }
        int captionY = fieldY + PanelTab.ROW;
        g.text(PanelTab.font(), tr("palettes.chromastudio.worldedit.preview"), in.x(), captionY + 1, Theme.DIM, false);
        drawPreview(
                g,
                new Bounds(in.x(), captionY + LINE, in.w(), save.getY() - 2 * PanelTab.GAP - captionY - LINE),
                mouseX,
                mouseY);
        if (note == null) return;
        int noteW = in.right() - noteX, noteY = save.getY();
        PaletteDialogs.Fitted shown = PaletteDialogs.fit(PanelTab.font().getSplitter(), note, noteW, 1);
        PaletteDialogs.drawLines(g, shown, noteX, noteY + 4, noteColour);
        if (shown.cut() && PaletteDialogs.over(mouseX, mouseY, noteX, noteY, noteW, Widgets.H))
            g.setTooltipForNextFrame(PanelTab.font(), PanelTab.font().split(note, 200), mouseX, mouseY);
    }

    private void drawPreview(GuiGraphicsExtractor g, Bounds area, int mouseX, int mouseY) {
        g.fill(area.x(), area.y(), area.right(), area.bottom(), Theme.WELL);
        int fit = Math.max(1, (area.h() - 4) / LINE);
        List<WorldEditPattern.Piece> pieces = pieces();
        scrolled = List.of();
        if (pieces == null) {
            List<FormattedCharSequence> lines = PanelTab.font().split(problem(), area.w() - 6);
            for (int i = 0; i < Math.min(fit, lines.size()); i++)
                g.text(PanelTab.font(), lines.get(i), area.x() + 3, area.y() + 3 + i * LINE, Theme.FAIR, false);
            g.outline(
                    commandField.getX() - 1,
                    commandField.getY() - 1,
                    commandField.getWidth() + 2,
                    Widgets.H + 2,
                    Theme.FIELD_BAD);
            return;
        }
        List<List<WorldEditPattern.Piece>> lines = wrap(pieces, area.w() - 6);
        PaletteDialogs.Fitted full = lines.size() > fit
                ? PaletteDialogs.fit(
                        PanelTab.font().getSplitter(),
                        Component.literal(command()),
                        g.guiWidth() - 16,
                        (g.guiHeight() - 12) / LINE)
                : null;
        if (full != null && full.cut()) {
            scrolled = wrap(pieces, area.w() - 6 - Widgets.BAR_W - 2);
            scroller.area = new Bounds(area.x(), area.y() + 3, area.w(), area.h() - 4);
            scroller.render(
                    g,
                    mouseX,
                    mouseY,
                    (gg, i, x, y, _, _, _) -> drawLine(gg, scrolled.get(i), x + 3 + (i > 0 ? INDENT : 0), y));
            return;
        }
        for (int i = 0; i < Math.min(fit, lines.size()); i++)
            drawLine(g, lines.get(i), area.x() + 3 + (i > 0 ? INDENT : 0), area.y() + 3 + i * LINE);
        if (full == null) return;
        g.text(PanelTab.font(), "...", area.right() - 12, area.bottom() - 10, Theme.DIM, false);
        if (area.contains(mouseX, mouseY))
            g.setTooltipForNextFrame(
                    PanelTab.font(),
                    full.lines().stream()
                            .map(Language.getInstance()::getVisualOrder)
                            .toList(),
                    mouseX,
                    mouseY);
    }

    private int columns() {
        return Math.min(COLUMNS, chips.size() + 1);
    }

    private int dropGap() {
        return Reorder.gap(
                dragX - stripArea.x(),
                dragY - stripArea.y() + strip.scrolled(),
                pitch,
                PanelTab.ROW,
                columns(),
                chips.size());
    }

    private void drawDrag(GuiGraphicsExtractor g) {
        Chip chip = chips.get(pressed);
        int w = chip.getWidth();
        int x = Math.clamp((int) dragX - w / 2, stripArea.x(), stripArea.right() - w),
                y = Math.clamp((int) dragY - Widgets.H / 2, stripArea.y(), stripArea.bottom() - Widgets.H);
        g.fill(x, y, x + w, y + Widgets.H, Theme.LIT_HOVER);
        g.outline(x, y, w, Widgets.H, Theme.HIGHLIGHT);
        Widgets.centred(g, chip.getMessage(), x + w / 2, y + 4, Theme.ON_LIT);
        int gap = dropGap();
        if (Reorder.target(pressed, gap) == pressed) return;
        int row = Reorder.row(dragY - stripArea.y() + strip.scrolled(), PanelTab.ROW, columns(), chips.size());
        int gapX = stripArea.x() + (gap - row * columns()) * pitch - 1,
                gapY = stripArea.y() + row * PanelTab.ROW - strip.scrolled();
        g.fill(gapX - 1, gapY - 1, gapX + 1, gapY + Widgets.H + 1, Theme.TEXT);
    }

    private static void drawLine(GuiGraphicsExtractor g, List<WorldEditPattern.Piece> line, int x, int y) {
        for (WorldEditPattern.Piece piece : line) {
            g.text(PanelTab.font(), piece.text(), x, y, colour(piece.kind()), false);
            x += PanelTab.font().width(piece.text());
        }
    }

    private static int colour(WorldEditPattern.Kind kind) {
        return switch (kind) {
            case COMMAND -> Theme.STRONG;
            case ARGUMENT -> Theme.INFO;
            case BLOCK -> Theme.TEXT;
            case SHARE, SEPARATOR -> Theme.DIM;
        };
    }

    private static List<List<WorldEditPattern.Piece>> wrap(List<WorldEditPattern.Piece> pieces, int width) {
        List<List<WorldEditPattern.Piece>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        int used = 0, start = 0;
        for (int i = 0; i < pieces.size(); i++) {
            if (pieces.get(i).kind() != WorldEditPattern.Kind.SEPARATOR && i < pieces.size() - 1) continue;
            List<WorldEditPattern.Piece> word = pieces.subList(start, i + 1);
            start = i + 1;
            int w = 0;
            for (WorldEditPattern.Piece piece : word) w += PanelTab.font().width(piece.text());
            if (used > 0 && used + w > width) {
                lines.add(new ArrayList<>());
                used = INDENT;
            }
            for (WorldEditPattern.Piece piece : word) {
                List<String> parts = w <= width - INDENT
                        ? List.of(piece.text())
                        : piece.text()
                                .codePoints()
                                .mapToObj(Character::toString)
                                .toList();
                for (String part : parts) {
                    int pw = PanelTab.font().width(part);
                    if (used > 0 && used + pw > width) {
                        lines.add(new ArrayList<>());
                        used = INDENT;
                    }
                    lines.getLast().add(new WorldEditPattern.Piece(piece.kind(), part));
                    used += pw;
                }
            }
        }
        return lines;
    }

    private int chipAt(double x, double y) {
        if (!stripArea.contains(x, y)) return -1;
        for (int i = 0; i < chips.size(); i++) if (chips.get(i).isMouseOver(x, y)) return i;
        return -1;
    }

    @Override
    boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        if (!scrolled.isEmpty() && scroller.mouseClicked(e)) return true;
        if (stripArea.contains(e.x(), e.y())) {
            widgets.setFocused(null);
            pressed = e.button() == InputConstants.MOUSE_BUTTON_LEFT ? chipAt(e.x(), e.y()) : -1;
            dragging = false;
            pressedX = e.x();
            pressedY = e.y();
            if (pressed < 0) strip.mouseClicked(e, doubled);
            return true;
        }
        return super.mouseClicked(e, doubled);
    }

    @Override
    boolean mouseScrolled(double x, double y, double h, double v) {
        return !scrolled.isEmpty() && scroller.mouseScrolled(x, y, v)
                || strip.mouseScrolled(x, y, h, v)
                || super.mouseScrolled(x, y, h, v);
    }

    @Override
    boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (pressed >= 0) {
            dragX = e.x();
            dragY = e.y();
            if (Math.hypot(dragX - pressedX, dragY - pressedY) >= DRAG_FROM) dragging = true;
            return true;
        }
        return scroller.mouseDragged(e) || strip.mouseDragged(e, dx, dy) || super.mouseDragged(e, dx, dy);
    }

    @Override
    boolean mouseReleased(MouseButtonEvent e) {
        if (pressed >= 0 && e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int from = pressed;
            boolean moved = dragging;
            pressed = -1;
            dragging = false;
            List<WorldEditPreset> all = new ArrayList<>(presetList());
            if (!moved) {
                chips.get(from).playDownSound(Minecraft.getInstance().getSoundManager());
                select(all.get(from));
            } else if (Reorder.move(all, from, dropGap()) != from) {
                keep(all, null);
                refresh();
            }
            return true;
        }
        return scroller.mouseReleased() || strip.mouseReleased(e) || super.mouseReleased(e);
    }

    private static final class BuiltIn extends Dialog {
        private final WorldEditDialog parent;

        BuiltIn(WorldEditDialog parent) {
            super(
                    tr("palettes.chromastudio.worldedit.builtin.title"),
                    WIDTH,
                    TITLE_H + 7 + PanelTab.ROW + 4 + Widgets.H);
            this.parent = parent;
        }

        @Override
        protected void build(Bounds in) {
            int count = WorldEditPreset.BUILT_IN.size(), pitch = (in.w() + PanelTab.GAP) / count;
            for (int i = 0; i < count; i++) {
                WorldEditPreset preset = WorldEditPreset.BUILT_IN.get(i);
                Chip chip = widgets.add(new Chip(
                        in.x() + i * pitch,
                        in.y(),
                        Component.literal(preset.name()),
                        () -> presetList().contains(preset),
                        () -> toggle(preset)));
                chip.setWidth(pitch - PanelTab.GAP);
            }
            Component done = tr("gui.done");
            widgets.button(in.right() - Widgets.buttonWidth(done), in.bottom() - Widgets.H, done, this::cancel);
        }

        private void toggle(WorldEditPreset preset) {
            List<WorldEditPreset> all = new ArrayList<>(presetList());
            if (!all.remove(preset)) all.add(preset);
            parent.keep(all, null);
        }

        @Override
        void cancel() {
            tab.open(parent);
        }
    }
}
