package dev.chromastudio.core.palette;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public record WorldEditPreset(String name, String before, String after) {
    public static final WorldEditPreset REPLACE = builtIn("//replace");
    public static final List<WorldEditPreset> BUILT_IN =
            List.of(builtIn("//set"), REPLACE, builtIn("//walls"), builtIn("//outline"), builtIn("//overlay"));
    public static final List<WorldEditPreset> DEFAULTS = BUILT_IN.subList(0, 4);

    private static final Pattern COMMAND = Pattern.compile("/+[^/\\s].*");
    private static final Pattern BRUSH = Pattern.compile("^br\\b");

    public WorldEditPreset {
        name = name.strip();
        before = before.strip();
        after = after.strip();
    }

    private static WorldEditPreset builtIn(String command) {
        return new WorldEditPreset(command, command, "");
    }

    public static boolean isCommand(String before) {
        return COMMAND.matcher(before.strip()).matches();
    }

    public boolean isBuiltIn() {
        return BUILT_IN.contains(this);
    }

    public boolean sameCommand(WorldEditPreset other) {
        return before.equals(other.before) && after.equals(other.after);
    }

    public String template(String pattern) {
        return after.isEmpty() ? before + " " + pattern : before + " " + pattern + " " + after;
    }

    public static String suggestName(String before, String after) {
        WorldEditPreset made = new WorldEditPreset("", before, after);
        for (WorldEditPreset p : BUILT_IN) if (p.sameCommand(made)) return p.name;
        String words = BRUSH.matcher((made.before + " " + made.after).strip().replaceFirst("^/+", ""))
                .replaceFirst("brush");
        return words.isEmpty() ? "" : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    public List<WorldEditPreset> in(List<WorldEditPreset> presets, @Nullable WorldEditPreset replaced) {
        List<WorldEditPreset> all = new ArrayList<>(presets);
        int at = all.indexOf(replaced);
        if (at < 0) all.add(this);
        else all.set(at, this);
        return all;
    }

    public boolean nameTaken(List<WorldEditPreset> others) {
        return named(name, others) || named(name, BUILT_IN) && !isBuiltIn();
    }

    static boolean named(String name, List<WorldEditPreset> all) {
        return all.stream().anyMatch(p -> p.name.equalsIgnoreCase(name.strip()));
    }
}
