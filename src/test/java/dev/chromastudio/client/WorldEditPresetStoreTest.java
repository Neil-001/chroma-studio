package dev.chromastudio.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.core.palette.WorldEditPreset;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldEditPresetStoreTest {
    private static final List<WorldEditPreset> ONE = List.of(new WorldEditPreset("Sphere", "//sphere", "5"));

    @TempDir
    Path dir;

    @Test
    void theDefaultsShowUntilSomethingIsSaved() {
        Path file = dir.resolve("chromastudio").resolve("worldedit.json");
        WorldEditPresetStore store = new WorldEditPresetStore(file);
        assertEquals(WorldEditPreset.DEFAULTS, store.all());
        assertFalse(Files.exists(file));
        assertTrue(store.set(ONE));
        assertEquals(ONE, store.all());
        assertEquals(ONE, new WorldEditPresetStore(file).all());
        assertTrue(store.set(List.of()));
        assertEquals(List.of(), new WorldEditPresetStore(file).all(), "removing every preset lasts");
    }

    @Test
    void aFileThatCantBeReadIsKeptAside() throws IOException {
        Path file = dir.resolve("worldedit.json");
        Files.writeString(file, "{\"format\": 99, \"presets\": []}");
        WorldEditPresetStore store = new WorldEditPresetStore(file);
        assertTrue(store.set(ONE), "even when nothing read the presets first");
        assertEquals("{\"format\": 99, \"presets\": []}", Files.readString(dir.resolve("worldedit.json.unreadable")));
        assertEquals(ONE, new WorldEditPresetStore(file).all());
    }
}
