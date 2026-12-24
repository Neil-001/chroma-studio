package dev.chromastudio.client.index;

import dev.chromastudio.client.ChromaStudioClient;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class BlockPainter {
    private static final int SMOOTH = 2;
    private static final double SIDE_LIGHT = 0.62, FRONT_LIGHT = 0.82, SOLID = 0.95;

    private record Quad(
            float[] x, float[] y, float[] z, float[] u, float[] v, Textures.Frame texture, int tint, double light) {
        double far() {
            return (z[0] + z[1] + z[2] + z[3]) / 4;
        }
    }

    private final Map<BlockState, List<BakedQuad>> models = new IdentityHashMap<>();
    private final Map<String, Textures.@Nullable Frame> textures = new HashMap<>();
    private final TintContext tint;

    private BlockPainter(TintContext tint) {
        this.tint = tint;
    }

    public static int[] paint(
            @Nullable BlockState[] cells,
            int sizeX,
            int sizeZ,
            double yaw,
            double pitch,
            int width,
            int height,
            TintContext tint) {
        return new BlockPainter(tint)
                .draw(cells, sizeX, sizeZ, Math.toRadians(yaw), Math.toRadians(pitch), width * SMOOTH, height * SMOOTH);
    }

    private int[] draw(@Nullable BlockState[] cells, int sizeX, int sizeZ, double yaw, double pitch, int w, int h) {
        List<Quad> quads = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) {
            BlockState state = cells[i];
            if (state == null) continue;
            for (BakedQuad q : models.computeIfAbsent(state, BlockPainter::model))
                add(quads, q, state, i % sizeX, i / (sizeX * sizeZ), i / sizeX % sizeZ, yaw, pitch);
        }
        float left = Float.MAX_VALUE, right = -left, low = left, high = -left;
        for (Quad q : quads)
            for (int i = 0; i < 4; i++) {
                left = Math.min(left, q.x[i]);
                right = Math.max(right, q.x[i]);
                low = Math.min(low, q.y[i]);
                high = Math.max(high, q.y[i]);
            }
        float scale = 0.92f * Math.min(w / (right - left), h / (high - low)),
                midX = (left + right) / 2,
                midY = (low + high) / 2;
        for (Quad q : quads)
            for (int i = 0; i < 4; i++) {
                q.x[i] = w / 2f + (q.x[i] - midX) * scale;
                q.y[i] = h / 2f + (q.y[i] - midY) * scale;
            }
        int[] out = new int[w * h];
        float[] depth = new float[w * h];
        Arrays.fill(depth, Float.MAX_VALUE);
        for (Quad q : quads) fill(q, out, depth, w, h, true);
        quads.sort(Comparator.comparingDouble(Quad::far).reversed());
        for (Quad q : quads) fill(q, out, depth, w, h, false);
        return halved(out, w, h);
    }

    private static List<BakedQuad> model(BlockState state) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        List<BakedQuad> out = new ArrayList<>();
        try {
            ChromaStudioClient.platform.modelParts(
                    Minecraft.getInstance()
                            .getModelManager()
                            .getBlockStateModelSet()
                            .get(state),
                    state,
                    RandomSource.create(42L),
                    parts);
            for (BlockStateModelPart part : parts) {
                for (Direction side : Direction.values()) out.addAll(part.getQuads(side));
                out.addAll(part.getQuads(null));
            }
        } catch (RuntimeException e) {
            ChromaStudioClient.LOGGER.warn("Couldn't draw {} on a palette card", state, e);
            return List.of();
        }
        return out;
    }

    private void add(
            List<Quad> quads, BakedQuad q, BlockState state, int cx, int cy, int cz, double yaw, double pitch) {
        Vector3f normal =
                new Vector3f(q.position(1)).sub(q.position(0)).cross(new Vector3f(q.position(2)).sub(q.position(0)));
        if (normal.lengthSquared() == 0) return;
        normal.normalize();
        if (turned(normal.x, normal.y, normal.z, yaw, pitch)[2] >= -1e-4) return;
        TextureAtlasSprite sprite = q.materialInfo().sprite();
        Textures.Frame texture = textures.computeIfAbsent(
                sprite.contents().name().toString(),
                _ -> Textures.read(
                        Minecraft.getInstance().getResourceManager(),
                        sprite.contents().name(),
                        false));
        if (texture == null) return;
        float[] x = new float[4], y = new float[4], z = new float[4], u = new float[4], v = new float[4];
        for (int i = 0; i < 4; i++) {
            float[] at = turned(
                    q.position(i).x() + cx,
                    q.position(i).y() + cy,
                    q.position(i).z() + cz,
                    yaw,
                    pitch);
            x[i] = at[0];
            y[i] = at[1];
            z[i] = at[2];
            u[i] = (UVPair.unpackU(q.packedUV(i)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * Textures.SIDE;
            v[i] = (UVPair.unpackV(q.packedUV(i)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * Textures.SIDE;
        }
        BlockTintSource source = q.materialInfo().isTinted()
                ? Minecraft.getInstance()
                        .getBlockColors()
                        .getTintSource(state, q.materialInfo().tintIndex())
                : null;
        int colour = source == null ? TintContext.NO_TINT : tint.colour(source, state);
        double light = q.materialInfo().lightEmission() > 0
                ? 1
                : Math.abs(normal.x) * SIDE_LIGHT + Math.abs(normal.y) + Math.abs(normal.z) * FRONT_LIGHT;
        quads.add(new Quad(
                x, y, z, u, v, texture, colour == TintContext.NO_TINT ? 0xFFFFFF : colour, Math.min(1, light)));
    }

    private static float[] turned(float x, float y, float z, double yaw, double pitch) {
        double x1 = x * Math.cos(yaw) + z * Math.sin(yaw), z1 = z * Math.cos(yaw) - x * Math.sin(yaw);
        return new float[] {
            (float) -x1,
            (float) -(y * Math.cos(pitch) + z1 * Math.sin(pitch)),
            (float) (z1 * Math.cos(pitch) - y * Math.sin(pitch))
        };
    }

    private static void fill(Quad q, int[] out, float[] depth, int w, int h, boolean solid) {
        triangle(q, 0, 1, 2, out, depth, w, h, solid);
        triangle(q, 0, 2, 3, out, depth, w, h, solid);
    }

    private static void triangle(Quad q, int a, int b, int c, int[] out, float[] depth, int w, int h, boolean solid) {
        float area = (q.x[b] - q.x[a]) * (q.y[c] - q.y[a]) - (q.x[c] - q.x[a]) * (q.y[b] - q.y[a]);
        if (Math.abs(area) < 1e-6) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(q.x[a], Math.min(q.x[b], q.x[c])))),
                x1 = Math.min(w - 1, (int) Math.ceil(Math.max(q.x[a], Math.max(q.x[b], q.x[c]))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(q.y[a], Math.min(q.y[b], q.y[c])))),
                y1 = Math.min(h - 1, (int) Math.ceil(Math.max(q.y[a], Math.max(q.y[b], q.y[c]))));
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) {
                float px = x + 0.5f, py = y + 0.5f;
                float wb = ((px - q.x[a]) * (q.y[c] - q.y[a]) - (q.x[c] - q.x[a]) * (py - q.y[a])) / area;
                float wc = ((q.x[b] - q.x[a]) * (py - q.y[a]) - (px - q.x[a]) * (q.y[b] - q.y[a])) / area,
                        wa = 1 - wb - wc;
                if (wa < 0 || wb < 0 || wc < 0) continue;
                float z = wa * q.z[a] + wb * q.z[b] + wc * q.z[c];
                int at = y * w + x;
                if (z >= depth[at] - 1e-4f) continue;
                int tx = Math.clamp((int) (wa * q.u[a] + wb * q.u[b] + wc * q.u[c]), 0, Textures.SIDE - 1),
                        ty = Math.clamp((int) (wa * q.v[a] + wb * q.v[b] + wc * q.v[c]), 0, Textures.SIDE - 1);
                float alpha = q.texture.alpha()[ty * Textures.SIDE + tx];
                if (alpha <= 0 || alpha >= SOLID != solid) continue;
                int colour = lit(q.texture.rgb()[ty * Textures.SIDE + tx], q.tint, q.light);
                if (solid) {
                    out[at] = 0xFF000000 | colour;
                    depth[at] = z;
                } else {
                    out[at] = over(colour, alpha, out[at]);
                }
            }
    }

    private static int lit(int rgb, int tint, double light) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            out |= (int) ((rgb >> shift & 0xFF) * (tint >> shift & 0xFF) / 255.0 * light) << shift;
        return out;
    }

    private static int over(int rgb, float alpha, int under) {
        float below = (under >>> 24) / 255f, total = alpha + below * (1 - alpha);
        int out = Math.round(total * 255) << 24;
        for (int shift = 0; shift <= 16; shift += 8)
            out |= Math.round(((rgb >> shift & 0xFF) * alpha + (under >> shift & 0xFF) * below * (1 - alpha)) / total)
                    << shift;
        return out;
    }

    private static int[] halved(int[] in, int w, int h) {
        int[] out = new int[w / SMOOTH * (h / SMOOTH)];
        for (int i = 0; i < out.length; i++) {
            int x = i % (w / SMOOTH) * SMOOTH, y = i / (w / SMOOTH) * SMOOTH;
            int[] sum = new int[4];
            for (int j = 0; j < SMOOTH * SMOOTH; j++) {
                int c = in[(y + j / SMOOTH) * w + x + j % SMOOTH], alpha = c >>> 24;
                sum[3] += alpha;
                for (int k = 0; k < 3; k++) sum[k] += (c >> 8 * k & 0xFF) * alpha;
            }
            if (sum[3] == 0) continue;
            out[i] = sum[3] / (SMOOTH * SMOOTH) << 24 | sum[2] / sum[3] << 16 | sum[1] / sum[3] << 8 | sum[0] / sum[3];
        }
        return out;
    }
}
