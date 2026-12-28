package dev.chromastudio.client.ui.tabs;

import static dev.chromastudio.client.ui.tabs.PaletteDialogs.tr;

import dev.chromastudio.client.WorldEditPresetStore;
import dev.chromastudio.client.ui.Bounds;
import dev.chromastudio.client.ui.Theme;
import dev.chromastudio.client.ui.Widgets;
import dev.chromastudio.core.palette.WorldEditPreset;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

final class WorldEditPresetDialog extends Dialog {
    private static final int WIDTH = 280;

    private final WorldEditDialog parent;
    private final @Nullable WorldEditPreset old;
    private final WorldEditPreset command;
    private String name;
    private EditBox field;
    private boolean warned;

    WorldEditPresetDialog(WorldEditDialog parent, @Nullable WorldEditPreset old, WorldEditPreset command) {
        super(
                tr(
                        old == null
                                ? "palettes.chromastudio.worldedit.preset.new.title"
                                : "palettes.chromastudio.worldedit.preset.edit.title"),
                WIDTH,
                TITLE_H + 7 + PanelTab.ROW + 14 + Widgets.H);
        this.parent = parent;
        this.old = old;
        this.command = command;
        name = command.name();
    }

    private WorldEditPreset made() {
        return new WorldEditPreset(name, command.before(), command.after());
    }

    private @Nullable Component problem() {
        if (name.isBlank()) return warned ? tr("palettes.chromastudio.name_needed") : null;
        List<WorldEditPreset> others =
                new ArrayList<>(WorldEditPresetStore.get().all());
        others.remove(old);
        return made().nameTaken(others) ? tr("palettes.chromastudio.name_taken") : null;
    }

    @Override
    protected void build(Bounds in) {
        boolean first = field == null;
        field = widgets.search(in.x(), in.y(), in.w(), tr("palettes.chromastudio.name_hint"), s -> {
            name = s;
            warned = false;
        });
        field.setValue(name);
        if (first) field.moveCursorToStart(true);
        widgets.setFocused(field);
        Component saveLabel = tr("palettes.chromastudio.worldedit.preset.keep"), cancel = CommonComponents.GUI_CANCEL;
        int y = in.bottom() - Widgets.H,
                saveX = in.right() - Widgets.buttonWidth(saveLabel),
                cancelX = saveX - PanelTab.GAP - Widgets.buttonWidth(cancel);
        widgets.button(saveX, y, saveLabel, this::confirm);
        widgets.button(cancelX, y, cancel, this::cancel);
        if (old != null)
            widgets.button(
                    in.x(),
                    y,
                    tr("palettes.chromastudio.delete").withColor(Theme.FIELD_BAD),
                    () -> parent.confirmDelete(old, () -> tab.open(this)));
    }

    @Override
    protected void draw(GuiGraphics g, Bounds in, int mouseX, int mouseY) {
        Component problem = problem();
        if (problem != null)
            g.renderOutline(
                    field.getX() - 1, field.getY() - 1, field.getWidth() + 2, field.getHeight() + 2, Theme.FIELD_BAD);
        String line = problem != null ? problem.getString() : command.template(WorldEditDialog.placeholder());
        g.drawString(
                PanelTab.font(),
                PanelTab.fit(line, in.w()),
                in.x(),
                in.y() + PanelTab.ROW + 2,
                problem != null ? Theme.BAD : Theme.DIM,
                false);
    }

    @Override
    protected boolean confirm() {
        warned = true;
        if (problem() != null) return true;
        parent.store(old, made(), old == null);
        cancel();
        return true;
    }

    @Override
    void cancel() {
        tab.open(parent);
    }
}
