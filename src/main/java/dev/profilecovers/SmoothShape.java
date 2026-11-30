package dev.profilecovers;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

final class SmoothShape {
    private static final int DETAIL = 3;
    private static final Map<Shape, Identifier> MASKS = new HashMap<>();

    private record Shape(int width, int height, int radius) {}

    private SmoothShape() {}

    static void draw(DrawContext context, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0 || color >>> 24 == 0) return;
        Shape shape = new Shape(width, height, Math.min(radius, Math.min(width, height) / 2));
        Identifier mask = MASKS.computeIfAbsent(shape, SmoothShape::createMask);
        int pixelWidth = width * DETAIL;
        int pixelHeight = height * DETAIL;
        context.drawTexture(RenderLayer::getGuiTextured, mask, x, y, 0, 0, width, height,
                pixelWidth, pixelHeight, pixelWidth, pixelHeight, color);
    }

    private static Identifier createMask(Shape shape) {
        int width = shape.width() * DETAIL;
        int height = shape.height() * DETAIL;
        float radius = shape.radius() * DETAIL;
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            float dy = Math.max(0, Math.abs(y + 0.5f - height / 2f) - (height / 2f - radius));
            for (int x = 0; x < width; x++) {
                float dx = Math.max(0, Math.abs(x + 0.5f - width / 2f) - (width / 2f - radius));
                float distance = (float) Math.hypot(dx, dy) - radius;
                int alpha = radius == 0 ? 255 : Math.round(255 * Math.clamp(0.5f - distance, 0f, 1f));
                image.setColorArgb(x, y, (alpha << 24) | 0x00ffffff);
            }
        }
        Identifier id = Identifier.of("profilecovers", "shape/" + width + "_" + height + "_" + shape.radius());
        var texture = new NativeImageBackedTexture(image);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
        texture.setFilter(true, false);
        return id;
    }
}
