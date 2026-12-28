package dev.chromastudio.startup.fabric;

import dev.chromastudio.startup.StartupTest;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class FabricStartupTest implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(_ -> {
            StartupTest test = new StartupTest();
            ClientTickEvents.END_CLIENT_TICK.register(_ -> test.tick());
        });
    }
}
