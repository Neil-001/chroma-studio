package dev.chromastudio.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Function;

final class SavedFile {
    private final Path file;
    private boolean unreadable;

    SavedFile(Path file) {
        this.file = file;
    }

    <T> T read(Function<String, T> parse, T otherwise) {
        if (!Files.exists(file)) return otherwise;
        try {
            return parse.apply(Files.readString(file));
        } catch (IOException | RuntimeException e) {
            unreadable = true;
            ChromaStudioClient.LOGGER.warn("Couldn't read {}", file, e);
            return otherwise;
        }
    }

    boolean write(String text) {
        try {
            Files.createDirectories(file.getParent());
            if (unreadable) {
                Path aside = file.resolveSibling(file.getFileName() + ".unreadable");
                for (int n = 2; Files.exists(aside); n++)
                    aside = file.resolveSibling(file.getFileName() + ".unreadable-" + n);
                Files.move(file, aside);
                ChromaStudioClient.LOGGER.warn("Kept the file that couldn't be read as {}", aside.getFileName());
                unreadable = false;
            }
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ignored) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            ChromaStudioClient.LOGGER.warn("Couldn't save {}", file, e);
            return false;
        }
    }
}
