package dev.chromastudio.client;

import dev.chromastudio.core.palette.WorldEditPreset;
import dev.chromastudio.core.palette.WorldEditPresetCodec;
import java.nio.file.Path;
import java.util.List;

public final class WorldEditPresetStore {
    private static WorldEditPresetStore instance;

    public static WorldEditPresetStore get() {
        if (instance == null)
            instance = new WorldEditPresetStore(ChromaStudioClient.platform
                    .configDir()
                    .resolve("chromastudio")
                    .resolve("worldedit.json"));
        return instance;
    }

    private final SavedFile file;
    private List<WorldEditPreset> all;

    public WorldEditPresetStore(Path file) {
        this.file = new SavedFile(file);
    }

    public List<WorldEditPreset> all() {
        if (all == null) all = file.read(WorldEditPresetCodec::fromJson, WorldEditPreset.DEFAULTS);
        return all;
    }

    public boolean set(List<WorldEditPreset> presets) {
        all();
        all = List.copyOf(presets);
        return file.write(WorldEditPresetCodec.toJson(all));
    }
}
