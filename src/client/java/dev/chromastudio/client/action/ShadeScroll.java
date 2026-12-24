package dev.chromastudio.client.action;

import dev.chromastudio.client.Keys;
import dev.chromastudio.client.ModSettings;
import dev.chromastudio.client.PaletteStore;
import dev.chromastudio.client.ShadeScrollMode;
import dev.chromastudio.client.index.BlockIndex;
import dev.chromastudio.client.index.Entry;
import dev.chromastudio.client.index.Kind;
import dev.chromastudio.client.ui.tabs.MatchState;
import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Scale;
import dev.chromastudio.core.color.TextureStats;
import dev.chromastudio.core.palette.Gradient;
import dev.chromastudio.core.palette.Palette;
import dev.chromastudio.core.palette.PaletteEntry;
import dev.chromastudio.core.palette.ShadeLadder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

public final class ShadeScroll {
    private ShadeScroll() {}

    private static final long LINGER_MS = 1500, REPLY_MS = 1500;
    private static final Set<Kind> SHAPELESS = Set.of(Kind.OTHER, Kind.PLANT, Kind.FLUID);

    public record Rung(Item item, int rgb) {}

    public record View(List<Rung> rungs, int at, @Nullable Component problem) {}

    private record Source(
            int build,
            ShadeScrollMode mode,
            @Nullable Palette palette,
            int entries,
            int slot,
            List<Object> choices,
            Optional<Component> refusal) {}

    private static List<Rung> rungs = List.of();
    private static @Nullable Source source;
    private static @Nullable Component problem;
    private static @Nullable Item shadeless;
    private static int at = -1;
    private static boolean unsent;
    private static long trustedUntil, shownUntil;

    private static boolean held() {
        Minecraft mc = Minecraft.getInstance();
        return ModSettings.shadeScroll != ShadeScrollMode.OFF
                && Keys.SHADE_SCROLL.isDown()
                && mc.gui.screen() == null
                && mc.player != null
                && !mc.player.isSpectator();
    }

    public static boolean scrolled(int amount) {
        if (amount == 0 || !held()) return false;
        follow();
        if (problem != null) return true;
        int next = at + (amount > 0 ? 1 : -1);
        if (ModSettings.shadeScroll == ShadeScrollMode.PALETTE)
            next = at < 0 ? (amount > 0 ? 0 : rungs.size() - 1) : Math.floorMod(next, rungs.size());
        if (next < 0 || next >= rungs.size() || next == at) return true;
        at = next;
        unsent = true;
        if (player().hasInfiniteMaterials()) put();
        return true;
    }

    public static void tick() {
        if (Minecraft.getInstance().player == null) {
            source = null;
            unsent = false;
            shownUntil = 0;
            return;
        }
        if (held()) {
            follow();
            shownUntil = Util.getMillis() + LINGER_MS;
        } else if (unsent) put();
    }

    public static Optional<View> view() {
        return Util.getMillis() < shownUntil ? Optional.of(new View(rungs, at, problem)) : Optional.empty();
    }

    private static LocalPlayer player() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) throw new IllegalStateException("There is no player");
        return player;
    }

    private static void put() {
        unsent = false;
        LocalPlayer player = player();
        int slot = player.getInventory().getSelectedSlot();
        ItemStack held = player.getInventory().getItem(slot);
        if (source == null || slot != source.slot || refusal(held).isPresent()) return;
        Item item = rungs.get(at).item;
        int count = Math.clamp(held.getCount(), 1, item.getDefaultMaxStackSize());
        boolean byCommand = !player.hasInfiniteMaterials();
        problem = Give.stack(new ItemStack(item, count), slot).orElse(null);
        if (problem != null) return;
        if (byCommand) HotbarFill.expectReply();
        trustedUntil = Util.getMillis() + REPLY_MS;
    }

    private static void follow() {
        if (unsent) return;
        MatchState.follow();
        LocalPlayer player = player();
        int slot = player.getInventory().getSelectedSlot();
        ShadeScrollMode mode = ModSettings.shadeScroll;
        Palette palette = mode == ShadeScrollMode.PALETTE ? PaletteStore.get().selected() : null;
        ItemStack stack = player.getInventory().getItem(slot);
        Source now = new Source(
                BlockIndex.get().version(),
                mode,
                palette,
                palette == null ? 0 : palette.entries.hashCode(),
                slot,
                choices(PaletteBlocks.scale()),
                Give.whyNot().or(() -> refusal(stack)));
        Item inHand = stack.getItem();
        int found = rungOf(inHand);
        if (now.equals(source)) {
            if (inHand == shadeless) return;
            if (problem == null && (found >= 0 || Util.getMillis() < trustedUntil)) {
                if (Util.getMillis() >= trustedUntil) at = found;
                return;
            }
        }
        source = now;
        rungs = List.of();
        at = -1;
        trustedUntil = 0;
        shadeless = null;
        problem = now.refusal.orElse(null);
        if (problem != null) return;
        if (!BlockIndex.get().ready()) {
            problem = Component.translatable("palettes.chromastudio.index_building");
            return;
        }
        if (mode == ShadeScrollMode.PALETTE) fromPalette(palette, inHand);
        else fromShades(inHand);
        if (problem != null) shadeless = inHand;
    }

    private static Optional<Component> refusal(ItemStack held) {
        if (held.isEmpty() || plainBlock(held.getItem(), held.getComponentsPatch())) return Optional.empty();
        if (!(held.getItem() instanceof BlockItem))
            return Optional.of(Component.translatable("shades.chromastudio.no_block"));
        return Optional.of(Component.translatable("shades.chromastudio.keeps", held.getHoverName()));
    }

    static boolean plainBlock(Item item, DataComponentPatch own) {
        return item instanceof BlockItem && own.isEmpty();
    }

    private static int rungOf(Item item) {
        for (int i = rungs.size() - 1; i >= 0; i--) if (rungs.get(i).item == item) return i;
        return -1;
    }

    static List<Object> choices(Scale scale) {
        return List.of(
                MatchState.filters().state(),
                ModSettings.shadeStep,
                PaletteBlocks.face(),
                scale,
                ModSettings.biomeMode,
                ModSettings.biome);
    }

    private static void fromPalette(@Nullable Palette palette, Item inHand) {
        List<Rung> found = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        if (palette != null) {
            for (PaletteEntry e : palette.entries) {
                Item item = PaletteBlocks.icon(e).getItem();
                Color colour = PaletteBlocks.colour(e);
                if (item instanceof BlockItem && seen.add(item))
                    found.add(new Rung(item, colour == null ? 0 : colour.rgb()));
            }
        }
        rungs = List.copyOf(found);
        if (rungs.isEmpty()) problem = Component.translatable("shades.chromastudio.no_palette");
        at = rungOf(inHand);
    }

    private static void fromShades(Item inHand) {
        Block block = inHand instanceof BlockItem item ? item.getBlock() : null;
        List<Entry> states = block == null ? List.of() : BlockIndex.get().statesOf(block);
        if (states.isEmpty()) {
            problem = Component.translatable("shades.chromastudio.no_block");
            return;
        }
        List<Entry> ladder = ladder(states.getFirst(), PaletteBlocks.scale());
        if (ladder.size() < 2) {
            problem = Component.translatable(
                    SHAPELESS.contains(states.getFirst().kind())
                            ? "shades.chromastudio.none"
                            : "shades.chromastudio.filtered",
                    states.getFirst().name());
            return;
        }
        rungs = ladder.stream()
                .map(e -> new Rung(
                        e.block().asItem(),
                        PaletteBlocks.stats(e).mean(Scale.T1).rgb()))
                .toList();
        at = ladder.indexOf(states.getFirst());
    }

    static List<Entry> ladder(Entry from, Scale scale) {
        if (SHAPELESS.contains(from.kind())) return List.of(from);
        List<Gradient.Candidate> others = MatchState.filters()
                .shapedLike(from, BlockIndex.get(), PaletteBlocks.face(), scale, PaletteBlocks.tint())
                .stream()
                .filter(e -> e.block().asItem() instanceof BlockItem)
                .map(ShadeScroll::candidate)
                .toList();
        return ShadeLadder.of(candidate(from), others, ModSettings.shadeStep / 100.0).stream()
                .map(Entry.class::cast)
                .toList();
    }

    private static Gradient.Candidate candidate(Entry e) {
        TextureStats look = PaletteBlocks.stats(e);
        return new Gradient.Candidate(e, look.distribution(Scale.T8), look.spread());
    }
}
