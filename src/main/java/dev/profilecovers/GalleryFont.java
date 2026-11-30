package dev.profilecovers;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Smooth text from a multi-channel distance field atlas. Instead of a custom shader, each requested
 * pixel size is rasterised once on the CPU into an ordinary alpha atlas and drawn as plain textured quads.
 */
final class GalleryFont {
    private static final int MAX_CACHED_SIZES = 12;
    private static final float THICKNESS = 0.04f;

    private record Glyph(float advance, boolean visible, float pl, float pb, float pr, float pt,
                         float al, float ab, float ar, float at) {
    }

    private record Placed(int u, int v, int w, int h, int dx, int dy) {
    }

    private static final class Baked {
        Identifier id;
        int width;
        int height;
        float size;
        final Map<Integer, Placed> glyphs = new HashMap<>();
    }

    private static GalleryFont instance;
    private static int counter;

    private final Map<Integer, Glyph> glyphs = new HashMap<>();
    private final LinkedHashMap<Integer, Baked> cache = new LinkedHashMap<>(16, 0.75f, true);
    private final int[] atlas;
    private final int atlasWidth;
    private final int atlasHeight;
    private final float range;
    private final float atlasEm;

    public static GalleryFont get() {
        if (instance == null) {
            instance = new GalleryFont("comfortaa");
        }
        return instance;
    }

    private GalleryFont(String name) {
        String base = "/assets/profilecovers/fonts/" + name;
        try (InputStream json = GalleryFont.class.getResourceAsStream(base + ".json");
             InputStream png = GalleryFont.class.getResourceAsStream(base + ".png")) {
            if (json == null || png == null) {
                throw new IllegalStateException("font files are missing: " + base);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(json, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject info = root.getAsJsonObject("atlas");
            range = info.get("distanceRange").getAsFloat();
            atlasEm = info.get("size").getAsFloat();

            BufferedImage image = ImageIO.read(png);
            atlasWidth = image.getWidth();
            atlasHeight = image.getHeight();
            atlas = image.getRGB(0, 0, atlasWidth, atlasHeight, null, 0, atlasWidth);

            for (JsonElement element : root.getAsJsonArray("glyphs")) {
                JsonObject g = element.getAsJsonObject();
                float advance = g.get("advance").getAsFloat();
                if (g.has("planeBounds") && g.has("atlasBounds")) {
                    JsonObject p = g.getAsJsonObject("planeBounds");
                    JsonObject a = g.getAsJsonObject("atlasBounds");
                    glyphs.put(g.get("unicode").getAsInt(), new Glyph(advance, true,
                            p.get("left").getAsFloat(), p.get("bottom").getAsFloat(), p.get("right").getAsFloat(), p.get("top").getAsFloat(),
                            a.get("left").getAsFloat(), a.get("bottom").getAsFloat(), a.get("right").getAsFloat(), a.get("top").getAsFloat()));
                } else {
                    glyphs.put(g.get("unicode").getAsInt(), new Glyph(advance, false, 0, 0, 0, 0, 0, 0, 0, 0));
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load font " + name, e);
        }
    }

    private Glyph glyph(int codePoint) {
        Glyph glyph = glyphs.get(codePoint);
        return glyph != null ? glyph : glyphs.get((int) '?');
    }

    private static float quantize(float size) {
        return Math.max(4f, Math.round(size * 4f) / 4f);
    }

    /** Width in pixels of the text at the given pixel size. */
    public float width(String text, float size) {
        float s = quantize(size);
        float width = 0f;
        for (int i = 0; i < text.length(); i++) {
            Glyph glyph = glyph(text.charAt(i));
            if (glyph != null) {
                width += glyph.advance * s;
            }
        }
        return width;
    }

    public void draw(DrawContext ctx, String text, float x, float baseline, float size, int argb) {
        if ((argb >>> 24) == 0 || text.isEmpty()) {
            return;
        }
        Baked baked = baked(quantize(size));
        float pen = x;
        int by = Math.round(baseline);
        for (int i = 0; i < text.length(); i++) {
            int codePoint = text.charAt(i);
            Glyph glyph = glyphs.get(codePoint);
            if (glyph == null) {
                codePoint = '?';
                glyph = glyphs.get(codePoint);
                if (glyph == null) {
                    continue;
                }
            }
            Placed p = baked.glyphs.get(codePoint);
            if (p != null) {
                ctx.drawTexture(RenderLayer::getGuiTextured, baked.id,
                        Math.round(pen) + p.dx, by + p.dy, p.u, p.v, p.w, p.h, baked.width, baked.height, argb);
            }
            pen += glyph.advance * baked.size;
        }
    }

    private Baked baked(float size) {
        int key = Math.round(size * 4f);
        Baked baked = cache.get(key);
        if (baked != null) {
            return baked;
        }
        baked = bake(size);
        cache.put(key, baked);
        if (cache.size() > MAX_CACHED_SIZES) {
            Iterator<Baked> oldest = cache.values().iterator();
            MinecraftClient.getInstance().getTextureManager().destroyTexture(oldest.next().id);
            oldest.remove();
        }
        return baked;
    }

    private Baked bake(float size) {
        Baked baked = new Baked();
        baked.size = size;
        baked.width = 512;
        int x = 1;
        int y = 1;
        int rowHeight = 0;
        for (Map.Entry<Integer, Glyph> entry : glyphs.entrySet()) {
            Glyph g = entry.getValue();
            if (!g.visible) {
                continue;
            }
            int x0 = (int) Math.floor(g.pl * size) - 1;
            int x1 = (int) Math.ceil(g.pr * size) + 1;
            int y0 = (int) Math.floor(-g.pt * size) - 1;
            int y1 = (int) Math.ceil(-g.pb * size) + 1;
            int w = x1 - x0;
            int h = y1 - y0;
            if (x + w + 1 > baked.width) {
                x = 1;
                y += rowHeight + 1;
                rowHeight = 0;
            }
            baked.glyphs.put(entry.getKey(), new Placed(x, y, w, h, x0, y0));
            x += w + 1;
            rowHeight = Math.max(rowHeight, h);
        }
        baked.height = y + rowHeight + 1;

        int[] pixels = new int[baked.width * baked.height];
        java.util.Arrays.fill(pixels, 0x00FFFFFF);
        // sampled on a 2x2 sub-pixel grid, so the range is measured in half pixels
        float pxRange = Math.max(1f, range * size / atlasEm) * 2f;
        float thickness = THICKNESS + Math.max(0f, 18f - size) * 0.0035f;
        for (Map.Entry<Integer, Placed> entry : baked.glyphs.entrySet()) {
            Glyph g = glyphs.get(entry.getKey());
            Placed p = entry.getValue();
            float scaleX = (g.ar - g.al) / (g.pr - g.pl);
            float scaleY = (g.at - g.ab) / (g.pt - g.pb);
            // stay inside this glyph's cell, or the padding pixels pick up its neighbours in the atlas
            float minRow = atlasHeight - g.at + 0.5f;
            float maxRow = atlasHeight - g.ab - 0.5f;
            for (int j = 0; j < p.h; j++) {
                for (int i = 0; i < p.w; i++) {
                    float sum = 0f;
                    for (int sub = 0; sub < 4; sub++) {
                        float sx = (sub & 1) == 0 ? 0.25f : 0.75f;
                        float sy = (sub & 2) == 0 ? 0.25f : 0.75f;
                        float subY = -(p.dy + j + sy) / size;
                        float subRow = Math.max(minRow, Math.min(maxRow, atlasHeight - (g.ab + (subY - g.pb) * scaleY)));
                        float emX = (p.dx + i + sx) / size;
                        float column = Math.max(g.al + 0.5f, Math.min(g.ar - 0.5f, g.al + (emX - g.pl) * scaleX));
                        float distance = median(column, subRow) - 0.5f + thickness;
                        sum += Math.max(0f, Math.min(1f, distance * pxRange + 0.5f));
                    }
                    int alpha = Math.round(sum * 0.25f * 255f);
                    pixels[(p.v + j) * baked.width + p.u + i] = alpha << 24 | 0xFFFFFF;
                }
            }
        }
        baked.id = Identifier.of("profilecovers", "font/" + counter++);
        NativeImage image = new NativeImage(baked.width, baked.height, false);
        for (int row = 0; row < baked.height; row++) {
            for (int col = 0; col < baked.width; col++) {
                image.setColorArgb(col, row, pixels[row * baked.width + col]);
            }
        }
        var texture = new NativeImageBackedTexture(image);
        MinecraftClient.getInstance().getTextureManager().registerTexture(baked.id, texture);
        texture.setFilter(true, false);
        return baked;
    }

    /** Bilinear sample of the distance field: the median of the three channels, 0..1. */
    private float median(float x, float y) {
        float fx = x - 0.5f;
        float fy = y - 0.5f;
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        float tx = fx - x0;
        float ty = fy - y0;
        int xa = clamp(x0, atlasWidth - 1);
        int xb = clamp(x0 + 1, atlasWidth - 1);
        int ya = clamp(y0, atlasHeight - 1);
        int yb = clamp(y0 + 1, atlasHeight - 1);
        int p00 = atlas[ya * atlasWidth + xa];
        int p10 = atlas[ya * atlasWidth + xb];
        int p01 = atlas[yb * atlasWidth + xa];
        int p11 = atlas[yb * atlasWidth + xb];
        float r = channel(p00, p10, p01, p11, 16, tx, ty);
        float g = channel(p00, p10, p01, p11, 8, tx, ty);
        float b = channel(p00, p10, p01, p11, 0, tx, ty);
        return Math.max(Math.min(r, g), Math.min(Math.max(r, g), b)) / 255f;
    }

    private static float channel(int p00, int p10, int p01, int p11, int shift, float tx, float ty) {
        float top = ((p00 >> shift) & 0xFF) + (((p10 >> shift) & 0xFF) - ((p00 >> shift) & 0xFF)) * tx;
        float bottom = ((p01 >> shift) & 0xFF) + (((p11 >> shift) & 0xFF) - ((p01 >> shift) & 0xFF)) * tx;
        return top + (bottom - top) * ty;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }
}
