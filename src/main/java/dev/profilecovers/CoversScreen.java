package dev.profilecovers;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

final class CoversScreen extends Screen {
    private static final Identifier FONT = Identifier.of("profilecovers", "comfortaa");
    private static final int WIDTH = 460;
    private static final int HEIGHT = 250;
    private static final int SIDEBAR = 112;
    private static final int PANEL = 120;
    private static final int GRID = 132;
    private static final int GRID_TOP = 46;
    private static final int GRID_BOTTOM = 236;
    private static final int COLUMNS = 3;
    private static final int CARD_WIDTH = 100;
    private static final int CARD_HEIGHT = 68;
    private static final int GAP = 8;
    private static final int INK = 0xfff5f5f5;
    private static final int MUTED = 0xffb3b3b3;

    private final Map<String, Float> hovers = new HashMap<>();
    private long lastFrame = Util.getMeasuringTimeMs();
    private float dt;
    private float open;
    private float alpha;
    private float scroll;
    private float targetScroll;
    private float left;
    private float top;
    private float scale = 1;
    private boolean closing;

    CoversScreen() {
        super(Text.literal("Обложки профиля"));
        if (Catalog.failed) Catalog.retry();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        open = unit(open + dt * (closing ? -6.5f : 4.2f));
        if (closing && open == 0) {
            super.close();
            return;
        }
        alpha = 1 - (float) Math.pow(1 - open, 3);
        float zoom = 0.82f + 0.18f * alpha + (float) Math.sin(Math.PI * alpha) * 0.035f;
        scale = Math.min(1f, Math.min((width - 24f) / WIDTH, (height - 18f) / HEIGHT)) * zoom;
        left = (width - WIDTH * scale) * 0.5f;
        top = (height - HEIGHT * scale) * 0.5f;
        double mx = (mouseX - left) / scale;
        double my = (mouseY - top) / scale;
        ctx.fillGradient(0, 0, width, height, faded(0xff0d0d0d), faded(0xff080808));
        ctx.getMatrices().push();
        ctx.getMatrices().translate(left, top, 0);
        ctx.getMatrices().scale(scale, scale, 1);
        panel(ctx, 0, SIDEBAR);
        panel(ctx, PANEL, WIDTH - PANEL);
        drawSidebar(ctx, mx, my);
        drawGallery(ctx, now, mx, my);
        ctx.getMatrices().pop();
    }

    private void panel(DrawContext ctx, int x, int w) {
        rounded(ctx, x + 1, 4, w, HEIGHT, 14, faded(0x77000000));
        rounded(ctx, x, 0, w, HEIGHT, 14, faded(0xff494949));
        rounded(ctx, x + 1, 1, w - 2, HEIGHT - 2, 13, faded(0xff191919));
    }

    private void drawSidebar(DrawContext ctx, double mx, double my) {
        rounded(ctx, 13, 15, 8, 8, 4, faded(INK));
        label(ctx, "Profile Covers", 27, 14, INK);
        label(ctx, Catalog.covers.size() + " обложек", 27, 27, MUTED);
        rounded(ctx, 8, 48, 96, 23, 7, faded(0xff323232));
        rounded(ctx, 3, 53, 2, 13, 1, faded(INK));
        rounded(ctx, 16, 54, 12, 10, 2, faded(0xffdddddd));
        ctx.fill(18, 56, 26, 62, faded(0xff3c3c3c));
        label(ctx, "Обложки", 34, 54, INK);
        button(ctx, "Стандартная", 8, 218, 96, 23, mx, my, ProfileCovers.selected.isEmpty());
    }

    private void drawGallery(DrawContext ctx, long now, double mx, double my) {
        label(ctx, "Обложки профиля", GRID, 13, INK);
        rounded(ctx, GRID, 32, Math.max(1, Math.round(22 * alpha)), 2, 1, faded(INK));
        button(ctx, "Обновить", 367, 10, 81, 22, mx, my, false);

        var covers = Catalog.covers;
        float max = maxScroll(covers.size());
        targetScroll = Math.clamp(targetScroll, 0f, max);
        scroll = Math.clamp(scroll + (targetScroll - scroll) * Math.min(1f, dt * 14f), 0f, max);
        ctx.enableScissor(GRID - 3, GRID_TOP - 3, WIDTH - 5, GRID_BOTTOM + 3);
        if (covers.isEmpty()) {
            label(ctx, Catalog.failed ? "Каталог недоступен" : "Загрузка обложек…", GRID, 58, MUTED);
        }
        int first = Math.max(0, (int) (scroll / (CARD_HEIGHT + GAP))) * COLUMNS;
        for (int i = first; i < covers.size(); i++) {
            int x = GRID + i % COLUMNS * (CARD_WIDTH + GAP);
            int y = cardY(i);
            if (y >= GRID_BOTTOM + 3) break;
            var cover = covers.get(i);
            boolean active = cover.id().equals(ProfileCovers.selected);
            boolean hot = my >= GRID_TOP && my < GRID_BOTTOM && inside(mx, my, x, y, CARD_WIDTH, CARD_HEIGHT);
            drawCard(ctx, now, cover, x, y, active, hot);
        }
        ctx.disableScissor();
        if (max > 0) {
            int track = GRID_BOTTOM - GRID_TOP;
            int thumb = Math.max(18, Math.round(track * track / (track + max)));
            int pos = GRID_TOP + Math.round((track - thumb) * scroll / max);
            rounded(ctx, 453, pos, 2, thumb, 1, faded(0xff979797));
        }
    }

    private void drawCard(DrawContext ctx, long now, Catalog.Cover cover,
                          int x, int y, boolean active, boolean hot) {
        float hover = hover(cover.id(), hot);
        int drawY = y - Math.round(hover * 2);
        rounded(ctx, x, drawY, CARD_WIDTH, CARD_HEIGHT, 8,
                faded(active ? INK : gray(62 + Math.round(40 * hover))));
        rounded(ctx, x + 1, drawY + 1, CARD_WIDTH - 2, CARD_HEIGHT - 2, 7,
                faded(gray(36 + Math.round(13 * hover))));
        boolean animated = cover.frames().size() > 1;
        var frame = Catalog.texture(cover.frames().getFirst());
        if (animated && (hot || active)) {
            Catalog.preload(cover);
            var next = Catalog.texture(cover.frame(now));
            if (next != null) frame = next;
        }
        if (frame == null) {
            rounded(ctx, x + 4, drawY + 4, 92, 47, 4, faded(0xff171717));
        } else {
            ctx.drawTexture(RenderLayer::getGuiTextured, frame, x + 4, drawY + 4,
                    0, 1, 92, 47, 176, 89, 256, 256, faded(INK));
        }
        if (animated) label(ctx, "Анимация", x + 6, drawY + 54, active ? INK : MUTED);
        if (active) {
            rounded(ctx, x + 88, drawY + 56, 5, 5, 2, faded(INK));
        }
    }

    private void label(DrawContext ctx, String text, int x, int y, int color) {
        if (alpha > 0.04f) ctx.drawText(textRenderer, styled(text), x, y, faded(color), false);
    }

    private static Text styled(String text) {
        return Text.literal(text).styled(style -> style.withFont(FONT));
    }

    private void button(DrawContext ctx, String text, int x, int y, int w, int h,
                        double mx, double my, boolean active) {
        float hover = hover(text, inside(mx, my, x, y, w, h));
        rounded(ctx, x, y, w, h, 7, faded(active ? 0xff949494 : gray(63 + Math.round(25 * hover))));
        rounded(ctx, x + 1, y + 1, w - 2, h - 2, 6,
                faded(active ? 0xffeeeeee : gray(39 + Math.round(21 * hover))));
        label(ctx, text, x + (w - textRenderer.getWidth(styled(text))) / 2, y + (h - 11) / 2,
                active ? 0xff171717 : INK);
    }

    private static void rounded(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        radius = Math.min(radius, Math.min(w, h) / 2);
        ctx.fill(x, y + radius, x + w, y + h - radius, color);
        for (int row = 0; row < radius; row++) {
            double dy = radius - row - 0.5;
            int inset = (int) Math.round(radius - Math.sqrt(radius * radius - dy * dy));
            ctx.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
            ctx.fill(x + inset, y + h - row - 1, x + w - inset, y + h - row, color);
        }
    }

    private float hover(String id, boolean hot) {
        float previous = hovers.getOrDefault(id, 0f);
        float value = previous + ((hot && !closing ? 1f : 0f) - previous) * Math.min(1f, dt * 12f);
        hovers.put(id, value);
        return value;
    }

    private int faded(int color) {
        return (Math.round((color >>> 24) * alpha) << 24) | (color & 0x00ffffff);
    }

    private static int gray(int value) {
        return 0xff000000 | value * 0x010101;
    }

    private static float unit(float value) {
        return Math.clamp(value, 0f, 1f);
    }

    private int cardY(int index) {
        return GRID_TOP + index / COLUMNS * (CARD_HEIGHT + GAP) - (int) scroll;
    }

    private static float maxScroll(int count) {
        int rows = (count + COLUMNS - 1) / COLUMNS;
        return Math.max(0, rows * (CARD_HEIGHT + GAP) - GAP - (GRID_BOTTOM - GRID_TOP));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        double mx = (x - left) / scale;
        double my = (y - top) / scale;
        if (!closing && inside(mx, my, PANEL, 0, WIDTH - PANEL, HEIGHT)) {
            targetScroll = Math.clamp(targetScroll - (float) vertical * 42f, 0f, maxScroll(Catalog.covers.size()));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || closing) return false;
        x = (x - left) / scale;
        y = (y - top) / scale;
        if (inside(x, y, 367, 10, 81, 22)) {
            Catalog.retry();
            return true;
        }
        if (inside(x, y, 8, 218, 96, 23)) {
            ProfileCovers.select("");
            return true;
        }
        if (y < GRID_TOP || y >= GRID_BOTTOM) return false;
        var covers = Catalog.covers;
        for (int i = 0; i < covers.size(); i++) {
            if (inside(x, y, GRID + i % COLUMNS * (CARD_WIDTH + GAP), cardY(i), CARD_WIDTH, CARD_HEIGHT)) {
                var cover = covers.get(i);
                ProfileCovers.select(cover.id());
                Catalog.preload(cover);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (ProfileCovers.isGalleryKey(key, scanCode)) {
            close();
            return true;
        }
        if (!closing && key == GLFW.GLFW_KEY_R) {
            Catalog.retry();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void close() {
        closing = true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }
}
