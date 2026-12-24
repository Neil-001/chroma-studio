package dev.chromastudio.client.neoforge;

import dev.chromastudio.client.ChromaCommand;
import dev.chromastudio.client.ChromaStudioClient;
import dev.chromastudio.client.ClientPlatform;
import dev.chromastudio.client.Keys;
import dev.chromastudio.client.action.Capture;
import dev.chromastudio.client.action.HotbarFill;
import dev.chromastudio.client.action.ShadeScroll;
import dev.chromastudio.client.index.BlockIndex;
import dev.chromastudio.client.ui.Hud;
import dev.chromastudio.client.ui.SettingsScreen;
import dev.chromastudio.client.ui.Tooltips;
import dev.chromastudio.client.ui.tabs.DioramaPip;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@Mod(value = ChromaStudioClient.MOD_ID, dist = Dist.CLIENT)
public final class ChromaStudioNeoForgeClient implements ClientPlatform {
    public ChromaStudioNeoForgeClient(IEventBus modBus, ModContainer container) {
        ChromaStudioClient.init(this);
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, modList) -> new SettingsScreen(modList));
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.registerCategory(Keys.CATEGORY);
            Keys.ALL.forEach(event::register);
        });
        modBus.addListener(
                RegisterGuiLayersEvent.class,
                event -> event.registerAboveAll(
                        Identifier.fromNamespaceAndPath(ChromaStudioClient.MOD_ID, "hud"),
                        (graphics, tick) -> Hud.render(graphics)));
        modBus.addListener(
                AddClientReloadListenersEvent.class,
                event -> event.addListener(
                        Identifier.fromNamespaceAndPath(ChromaStudioClient.MOD_ID, "index"),
                        BlockIndex.install(ModList.get().getMods().stream()
                                .map(mod -> mod.getModId() + " " + mod.getVersion())
                                .toList())));
        modBus.addListener(
                RegisterPictureInPictureRenderersEvent.class,
                event -> event.register(DioramaPip.State.class, DioramaPip::new));
        NeoForge.EVENT_BUS.addListener(
                ClientPlayerNetworkEvent.LoggingIn.class,
                event -> BlockIndex.get().worldJoined());
        NeoForge.EVENT_BUS.addListener(
                RegisterClientCommandsEvent.class,
                event -> event.getDispatcher().register(ChromaCommand.build()));
        NeoForge.EVENT_BUS.addListener(
                ItemTooltipEvent.class, event -> Tooltips.append(event.getItemStack(), event.getToolTip()));
        NeoForge.EVENT_BUS.addListener(
                RenderLevelStageEvent.AfterEntities.class,
                event -> Capture.render(event.getPoseStack(), event.getLevelRenderState().cameraRenderState.pos));
        NeoForge.EVENT_BUS.addListener(ClientChatReceivedEvent.System.class, event -> {
            if (HotbarFill.hidesFeedback(event.getMessage(), event.isOverlay())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(InputEvent.MouseScrollingEvent.class, event -> {
            double turned = event.getScrollDeltaY() != 0 ? event.getScrollDeltaY() : -event.getScrollDeltaX();
            if (ShadeScroll.scrolled((int) Math.signum(turned))) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(
                ClientTickEvent.Post.class, event -> ChromaStudioClient.tick(Minecraft.getInstance()));
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public Path gameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    @Override
    public boolean isModLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    @Override
    public boolean isFabric() {
        return false;
    }

    @Override
    public void modelParts(BlockStateModel model, BlockState state, RandomSource random, List<BlockModelPart> out) {
        model.collectParts(EmptyBlockAndTintGetter.INSTANCE, BlockPos.ZERO, state, random, out);
    }

    @Override
    public TextureAtlasSprite particleIcon(BlockStateModel model, BlockState state) {
        return model.particleIcon(EmptyBlockAndTintGetter.INSTANCE, BlockPos.ZERO, state);
    }

    @Override
    public void submitPicture(GuiGraphics g, PictureInPictureRenderState state) {
        g.submitPictureInPictureRenderState(state);
    }

    @Override
    public void sendChatCommand(String command) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.sendCommand(command);
    }
}
