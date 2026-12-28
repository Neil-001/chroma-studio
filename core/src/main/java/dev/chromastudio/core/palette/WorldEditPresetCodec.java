package dev.chromastudio.core.palette;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class WorldEditPresetCodec {
    public static final int FORMAT = 1;

    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private WorldEditPresetCodec() {}

    public static String toJson(List<WorldEditPreset> presets) {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        JsonArray all = new JsonArray();
        for (WorldEditPreset p : presets) {
            JsonObject preset = new JsonObject();
            preset.addProperty("name", p.name());
            preset.addProperty("before", p.before());
            preset.addProperty("after", p.after());
            all.add(preset);
        }
        o.add("presets", all);
        return GSON.toJson(o);
    }

    public static List<WorldEditPreset> fromJson(String json) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("This isn't valid JSON", e);
        }
        if (!(root instanceof JsonObject o) || !(o.get("presets") instanceof JsonArray all))
            throw new IllegalArgumentException("This isn't a list of presets");
        JsonElement format = o.get("format");
        if (format == null
                || !format.isJsonPrimitive()
                || !format.getAsJsonPrimitive().isNumber()
                || format.getAsDouble() != FORMAT)
            throw new IllegalArgumentException(
                    "This file has format " + format + ", and only format " + FORMAT + " can be read");
        List<WorldEditPreset> out = new ArrayList<>();
        for (JsonElement element : all) {
            if (!(element instanceof JsonObject p)) continue;
            String before = string(p.get("before")), after = string(p.get("after")), name = string(p.get("name"));
            if (!WorldEditPreset.isCommand(before)) continue;
            if (name.isBlank()) name = WorldEditPreset.suggestName(before, after);
            if (!WorldEditPreset.named(name, out)) out.add(new WorldEditPreset(name, before, after));
        }
        return out;
    }

    private static String string(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "";
    }
}
