package dev.chromastudio.startup;

import dev.chromastudio.api.ChromaStudioApi;
import dev.chromastudio.client.ui.ChromaScreen;
import dev.chromastudio.client.ui.SettingsScreen;
import dev.chromastudio.client.ui.tabs.WorldEditPresetsScreen;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.MixinEnvironment;

public final class StartupTest {
    private static final int LIMIT = 2400;
    private static final int SETTLE = 40;

    private record Step(String waitingFor, BooleanSupplier ready, Runnable then) {}

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<Step> steps = new ArrayDeque<>();
    private final List<Path> pictures = new ArrayList<>();
    private int waited;

    public StartupTest() {
        steps.add(new Step(
                "the title screen", () -> mc.gui.screen() != null && mc.gui.overlay() == null, this::createWorld));
        steps.add(new Step(
                "the world",
                () -> mc.player != null && mc.gui.screen() == null,
                () -> MixinEnvironment.getCurrentEnvironment().audit()));
        steps.add(new Step(
                "the block index",
                () -> !ChromaStudioApi.closest(0x808080, 1).isEmpty(),
                () -> ChromaScreen.open(null)));
        for (String tab : ChromaScreen.tabIds()) {
            steps.add(new Step("the window", this::windowSettled, () -> ChromaScreen.open(tab)));
            steps.add(new Step("the " + tab + " tab", this::windowSettled, () -> capture(tab)));
        }
        steps.add(new Step(
                "the window", this::windowSettled, () -> mc.gui.setScreen(new SettingsScreen(mc.gui.screen()))));
        steps.add(new Step(
                "the settings",
                () -> waited > SETTLE && mc.gui.screen() instanceof SettingsScreen,
                () -> capture("settings")));
        steps.add(new Step(
                "the settings",
                () -> waited > SETTLE,
                () -> mc.gui.setScreen(new WorldEditPresetsScreen(mc.gui.screen()))));
        steps.add(new Step(
                "the WorldEdit presets",
                () -> waited > SETTLE && mc.gui.screen() instanceof WorldEditPresetsScreen,
                () -> capture("worldedit_presets")));
        steps.add(new Step(
                "the pictures", () -> waited > SETTLE && pictures.stream().allMatch(Files::exists), this::pass));
    }

    public void tick() {
        Step step = steps.peek();
        if (step == null) return;
        if (++waited > LIMIT)
            throw new IllegalStateException("Gave up waiting for " + step.waitingFor() + " on " + mc.gui.screen());
        if (!step.ready().getAsBoolean()) return;
        steps.remove();
        waited = 0;
        step.then().run();
    }

    private boolean windowSettled() {
        return waited > SETTLE && mc.gui.screen() instanceof ChromaScreen;
    }

    private void createWorld() {
        mc.options.pauseOnLostFocus = false;
        mc.options.tutorialStep = TutorialSteps.NONE;
        LevelSettings settings = new LevelSettings(
                "startup",
                GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                true,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows()
                .createFreshLevel(
                        "startup",
                        settings,
                        new WorldOptions(0, false, false),
                        WorldPresets::createTestWorldDimensions,
                        mc.gui.screen());
    }

    private void capture(String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, _ -> {});
        pictures.add(Path.of("screenshots", name + ".png"));
    }

    private void pass() {
        try {
            Files.writeString(Path.of("passed"), "");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        mc.stop();
    }
}
