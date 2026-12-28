package dev.chromastudio.startup.neoforge;

import dev.chromastudio.startup.StartupTest;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "chromastudio_startup", dist = Dist.CLIENT)
public final class NeoForgeStartupTest {
    public NeoForgeStartupTest() {
        NeoForge.EVENT_BUS.addListener(ClientStartedEvent.class, event -> {
            StartupTest test = new StartupTest();
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, tick -> test.tick());
        });
    }
}
