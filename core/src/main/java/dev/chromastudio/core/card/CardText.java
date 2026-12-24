package dev.chromastudio.core.card;

import dev.chromastudio.core.palette.Palette;
import dev.chromastudio.core.palette.PaletteEntry;
import dev.chromastudio.core.palette.ShareString;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

public final class CardText {
    private static final String COLOURS = "#";
    private static final int LONGEST = 1 << 16;
    private static final byte[] COMMON = String.join(
                    ",",
                    "wall=minecraft:",
                    "frame=minecraft:",
                    "roof=minecraft:",
                    "base=minecraft:",
                    "window=minecraft:",
                    "door=minecraft:",
                    "facing=north,half=bottom",
                    "axis=x",
                    "waterlogged=true",
                    "powder",
                    "carpet",
                    "glazed_terracotta",
                    "stained_glass_pane",
                    "candle",
                    "lantern",
                    "leaves",
                    "sapling",
                    "coral_block",
                    "amethyst",
                    "calcite",
                    "tuff_bricks",
                    "polished_tuff",
                    "chiseled_tuff",
                    "smooth_basalt",
                    "polished_basalt",
                    "polished_blackstone_bricks",
                    "gilded_blackstone",
                    "obsidian",
                    "netherrack",
                    "red_nether_bricks",
                    "crimson",
                    "warped",
                    "stem",
                    "hyphae",
                    "nylium",
                    "purpur_pillar",
                    "end_stone_bricks",
                    "dark_prismarine",
                    "prismarine_bricks",
                    "sea_lantern",
                    "waxed_oxidized_cut_copper",
                    "waxed_weathered_copper",
                    "waxed_exposed_copper",
                    "raw_iron_block",
                    "gold_block",
                    "iron_block",
                    "coal_block",
                    "quartz_pillar",
                    "smooth_quartz",
                    "quartz_bricks",
                    "chiseled_quartz_block",
                    "smooth_red_sandstone",
                    "cut_sandstone",
                    "smooth_sandstone",
                    "gravel",
                    "clay",
                    "packed_mud",
                    "mud_bricks",
                    "coarse_dirt",
                    "rooted_dirt",
                    "podzol",
                    "moss_block",
                    "hay_block",
                    "bone_block",
                    "deepslate_tiles",
                    "cracked_deepslate_bricks",
                    "polished_deepslate",
                    "cobbled_deepslate",
                    "mossy_cobblestone",
                    "mossy_stone_bricks",
                    "cracked_stone_bricks",
                    "chiseled_stone_bricks",
                    "smooth_stone",
                    "polished_andesite",
                    "polished_diorite",
                    "polished_granite",
                    "bricks",
                    "stone_bricks",
                    "andesite",
                    "diorite",
                    "granite",
                    "cobblestone",
                    "bamboo_mosaic",
                    "bamboo_block",
                    "pale_oak",
                    "mangrove",
                    "cherry",
                    "dark_oak",
                    "acacia",
                    "jungle",
                    "birch",
                    "spruce",
                    "stripped_oak_log",
                    "stripped_spruce_log",
                    "_wood",
                    "_log",
                    "_stairs",
                    "_slab",
                    "_wall",
                    "_fence",
                    "_trapdoor",
                    "_door",
                    "_planks",
                    "magenta_",
                    "purple_",
                    "pink_",
                    "lime_",
                    "green_",
                    "cyan_",
                    "light_blue_",
                    "blue_",
                    "yellow_",
                    "orange_",
                    "red_",
                    "brown_",
                    "black_",
                    "gray_",
                    "light_gray_",
                    "white_wool",
                    "white_concrete",
                    "white_terracotta",
                    ShareString.PREFIX)
            .getBytes(StandardCharsets.US_ASCII);

    private CardText() {}

    public static byte[] pack(Palette p) {
        StringBuilder text = new StringBuilder(ShareString.encode(p).replace('\n', ' '));
        p.house.forEach(
                (role, block) -> text.append('\n').append(role).append('=').append(block));
        if (!p.colours.isEmpty()) {
            text.append('\n').append(COLOURS);
            for (PaletteEntry e : p.entries)
                text.append(
                                p.colours.containsKey(e.idWithProperties())
                                        ? HexFormat.of().toHexDigits(p.colours.get(e.idWithProperties()), 6)
                                        : "")
                        .append(',');
        }
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        try {
            deflater.setDictionary(COMMON);
            deflater.setInput(text.toString().getBytes(StandardCharsets.UTF_8));
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer));
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static void colours(Palette p, String[] hex) {
        for (int i = 0; i < Math.min(hex.length, p.entries.size()); i++)
            if (hex[i].length() == 6)
                p.colours.put(p.entries.get(i).idWithProperties(), HexFormat.fromHexDigits(hex[i]));
    }

    public static Optional<Palette> unpack(byte[] packed) {
        Inflater inflater = new Inflater(true);
        try {
            inflater.setDictionary(COMMON);
            inflater.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            while (!inflater.finished()) {
                int n = inflater.inflate(buffer);
                if (n == 0 && !inflater.finished() || out.size() > LONGEST) return Optional.empty();
                out.write(buffer, 0, n);
            }
            String[] lines = out.toString(StandardCharsets.UTF_8).split("\n");
            Palette p = ShareString.decode(lines[0]);
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].startsWith(COLOURS)) {
                    colours(p, lines[i].substring(COLOURS.length()).split(",", -1));
                    continue;
                }
                int equals = lines[i].indexOf('=');
                if (equals > 0) p.house.put(lines[i].substring(0, equals), lines[i].substring(equals + 1));
            }
            return Optional.of(p);
        } catch (DataFormatException | IllegalArgumentException ignored) {
            return Optional.empty();
        } finally {
            inflater.end();
        }
    }
}
