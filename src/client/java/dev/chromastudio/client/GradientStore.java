package dev.chromastudio.client;

import dev.chromastudio.core.palette.GradientCodec;
import dev.chromastudio.core.palette.StoredGradient;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class GradientStore {
    private static final Comparator<StoredGradient> BY_NAME = (a, b) -> a.name().compareToIgnoreCase(b.name());
    private static GradientStore instance;

    public static synchronized GradientStore get() {
        if (instance == null)
            instance = new GradientStore(ChromaStudioClient.platform
                    .configDir()
                    .resolve("chromastudio")
                    .resolve("gradients.json"));
        return instance;
    }

    private final SavedFile file;
    private final List<StoredGradient> all = new ArrayList<>();
    private boolean loaded;

    public GradientStore(Path file) {
        this.file = new SavedFile(file);
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        all.clear();
        all.addAll(file.read(GradientCodec::fromJson, List.of()));
        all.sort(BY_NAME);
    }

    public synchronized void reload() {
        loaded = false;
        load();
    }

    public synchronized List<StoredGradient> all() {
        load();
        return List.copyOf(all);
    }

    public synchronized StoredGradient get(String name) {
        load();
        for (StoredGradient g : all) if (g.name().equalsIgnoreCase(name.strip())) return g;
        return null;
    }

    public synchronized boolean put(StoredGradient g) {
        load();
        all.removeIf(old -> old.name().equalsIgnoreCase(g.name()));
        all.add(g);
        all.sort(BY_NAME);
        return save();
    }

    public synchronized boolean delete(String name) {
        load();
        return all.removeIf(g -> g.name().equalsIgnoreCase(name.strip())) && save();
    }

    private boolean save() {
        return file.write(GradientCodec.toJson(all));
    }
}
