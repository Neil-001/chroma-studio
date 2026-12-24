package dev.chromastudio.core.palette;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.chromastudio.core.color.Color;
import java.util.regex.Pattern;

public final class PaletteCodec {
    public static final int FORMAT = 1;

    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

    private PaletteCodec() {}

    public static String toJson(Palette p) {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        o.addProperty("name", p.name == null ? "" : p.name);
        JsonArray tags = new JsonArray();
        if (p.tags != null) for (String tag : p.tags) tags.add(tag);
        o.add("tags", tags);
        o.addProperty("notes", p.notes == null ? "" : p.notes);
        JsonArray entries = new JsonArray();
        for (PaletteEntry e : p.entries) {
            JsonObject entry = new JsonObject();
            entry.addProperty("block", e.blockId());
            entry.addProperty("properties", e.properties());
            entry.addProperty("weight", e.weight());
            Integer colour = p.colours.get(e.idWithProperties());
            if (colour != null) entry.addProperty("colour", Color.ofRgb(colour).hex());
            entries.add(entry);
        }
        o.add("entries", entries);
        if (!p.house.isEmpty()) {
            JsonObject house = new JsonObject();
            p.house.forEach(house::addProperty);
            o.add("house", house);
        }
        return GSON.toJson(o);
    }

    public static Palette fromJson(String json) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json == null ? "" : json);
        } catch (JsonParseException e) {
            throw new UnreadablePalette(UnreadablePalette.Reason.NOT_JSON, e);
        }
        if (!root.isJsonObject()) throw new UnreadablePalette(UnreadablePalette.Reason.NOT_PALETTE);
        JsonObject o = root.getAsJsonObject();
        JsonElement format = o.get("format");
        if (format == null
                || !format.isJsonPrimitive()
                || !format.getAsJsonPrimitive().isNumber())
            throw new UnreadablePalette(UnreadablePalette.Reason.NO_FORMAT);
        if (format.getAsDouble() != FORMAT)
            throw new UnreadablePalette(
                    UnreadablePalette.Reason.OTHER_FORMAT, format.getAsString(), String.valueOf(FORMAT));

        Palette p = new Palette(string(o.get("name"), ""));
        p.notes = string(o.get("notes"), "");
        if (o.get("tags") instanceof JsonArray tags) {
            for (JsonElement tag : tags) {
                String s = string(tag, "");
                if (!s.isEmpty()) p.tags.add(s);
            }
        }
        if (o.get("entries") instanceof JsonArray entries) {
            for (JsonElement element : entries) {
                if (!(element instanceof JsonObject entry)) continue;
                String block = string(entry.get("block"), "");
                if (block.isBlank()) continue;
                PaletteEntry e =
                        new PaletteEntry(block, string(entry.get("properties"), ""), weight(entry.get("weight")));
                p.entries.add(e);
                String colour = string(entry.get("colour"), "");
                if (HEX.matcher(colour).matches())
                    p.colours.put(e.idWithProperties(), Integer.parseInt(colour.substring(1), 16));
            }
        }
        if (o.get("house") instanceof JsonObject house) {
            for (String role : house.keySet()) {
                String block = string(house.get(role), "");
                if (!block.isBlank()) p.house.put(role, block);
            }
        }
        return p;
    }

    private static String string(JsonElement e, String fallback) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : fallback;
    }

    private static int weight(JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return 1;
        double w = e.getAsDouble();
        return w >= 1 && w <= Integer.MAX_VALUE ? (int) w : 1;
    }
}
