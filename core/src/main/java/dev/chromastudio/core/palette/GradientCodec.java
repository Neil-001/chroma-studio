package dev.chromastudio.core.palette;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.chromastudio.core.color.Color;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class GradientCodec {
    public static final int FORMAT = 1;

    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private GradientCodec() {}

    public static String toJson(List<StoredGradient> gradients) {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        JsonArray all = new JsonArray();
        for (StoredGradient g : gradients) all.add(toJson(g));
        o.add("gradients", all);
        return GSON.toJson(o);
    }

    private static JsonObject toJson(StoredGradient g) {
        JsonObject o = new JsonObject();
        o.addProperty("name", g.name());
        JsonArray stops = new JsonArray();
        for (StoredGradient.Stop s : g.stops()) {
            JsonObject stop = new JsonObject();
            stop.addProperty("colour", Color.ofRgb(s.rgb()).hex());
            PaletteEntry block = s.block();
            if (block != null) block(stop, block);
            stops.add(stop);
        }
        o.add("stops", stops);
        o.addProperty("steps", g.steps());
        o.addProperty("easing", g.easing());
        o.addProperty("arc", g.arc());
        o.addProperty("spread", g.spread());
        o.addProperty("fit", g.fit());
        o.addProperty("kind", g.kind());
        JsonArray blocks = new JsonArray();
        for (StoredGradient.Step s : g.blocks()) {
            JsonObject step = new JsonObject();
            step.addProperty("ideal", Color.ofRgb(s.ideal()).hex());
            block(step, s.block());
            step.addProperty("by_hand", s.byHand());
            blocks.add(step);
        }
        o.add("blocks", blocks);
        return o;
    }

    private static void block(JsonObject o, PaletteEntry e) {
        o.addProperty("block", e.blockId());
        o.addProperty("properties", e.properties());
    }

    public static List<StoredGradient> fromJson(String json) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json == null ? "" : json);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("This isn't valid JSON", e);
        }
        if (!root.isJsonObject()) throw new IllegalArgumentException("This isn't a list of gradients");
        JsonObject o = root.getAsJsonObject();
        if (!o.has("format")) throw new IllegalArgumentException("This file has no format number");
        JsonElement format = o.get("format");
        if (!format.isJsonPrimitive() || !format.getAsJsonPrimitive().isNumber() || format.getAsDouble() != FORMAT) {
            throw new IllegalArgumentException(
                    "This file has format " + format + ", and only format " + FORMAT + " can be read");
        }
        List<StoredGradient> out = new ArrayList<>();
        if (o.get("gradients") instanceof JsonArray all) {
            for (JsonElement element : all) {
                if (!(element instanceof JsonObject g)) continue;
                StoredGradient read = gradient(g);
                if (read != null) out.add(read);
            }
        }
        return out;
    }

    private static @Nullable StoredGradient gradient(JsonObject o) {
        String name = string(o.get("name"), "");
        List<StoredGradient.Stop> stops = new ArrayList<>();
        if (o.get("stops") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (!(element instanceof JsonObject stop)) continue;
                Integer rgb = colour(stop.get("colour"));
                PaletteEntry block = block(stop);
                if (rgb == null && block == null) continue;
                stops.add(new StoredGradient.Stop(rgb == null ? 0 : rgb, block));
            }
        }
        if (name.isBlank() || stops.size() < 2) return null;
        List<StoredGradient.Step> blocks = new ArrayList<>();
        if (o.get("blocks") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (!(element instanceof JsonObject step)) continue;
                PaletteEntry block = block(step);
                if (block == null) continue;
                Integer ideal = colour(step.get("ideal"));
                blocks.add(new StoredGradient.Step(ideal == null ? 0 : ideal, block, bool(step.get("by_hand"))));
            }
        }
        int steps = o.get("steps") instanceof JsonPrimitive p && p.isNumber() ? (int) p.getAsDouble() : blocks.size();
        return new StoredGradient(
                name,
                stops,
                steps,
                string(o.get("easing"), ""),
                string(o.get("arc"), ""),
                bool(o.get("spread")),
                string(o.get("kind"), ""),
                blocks,
                string(o.get("fit"), ""));
    }

    private static @Nullable PaletteEntry block(JsonObject o) {
        String id = string(o.get("block"), "");
        return id.isBlank() ? null : new PaletteEntry(id, string(o.get("properties"), ""));
    }

    private static @Nullable Integer colour(@Nullable JsonElement e) {
        String hex = string(e, "");
        try {
            return hex.isEmpty() ? null : Color.fromHex(hex).rgb();
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static boolean bool(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static String string(@Nullable JsonElement e, String fallback) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : fallback;
    }
}
