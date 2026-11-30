package dev.profilecovers;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

final class CoversScreen extends Screen {
    private static final Identifier FONT = Identifier.of("profilecovers", "comfortaa");
    private static final int PANEL_WIDTH = 454;
    private static final int PANEL_HEIGHT = 234;
    private static final int GRID = 128;
    private static final int PAGE_SIZE = 6;
    private static final int INK = 0xfff4f4f4;
    private static final int MUTED = 0xffb3b3b3;
    private final long opened = Util.getMeasuringTimeMs();
    private int page;
    private float scale;
    private float left;
    private float top;

    CoversScreen() {
        super(Text.literal("Обложки профиля"));
        if (Catalog.failed) Catalog.retry();
        var covers = Catalog.covers;
        for (int i = 0; i < covers.size(); i++) {
            if (covers.get(i).id().equals(ProfileCovers.selected)) page = i / PAGE_SIZE;
        }
    }

    @Override
    protected void init() {
        scale = Math.min(1f, Math.min((width - 16f) / PANEL_WIDTH, (height - 16f) / PANEL_HEIGHT));
        left = (width - PANEL_WIDTH * scale) / 2;
        top = (height - PANEL_HEIGHT * scale) / 2;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        float progress = Math.min(1, (now - opened) / 190f);
        float y = top + slide(progress);
        double mx = (mouseX - left) / scale;
        double my = (mouseY - y) / scale;
        ctx.fill(0, 0, width, height, (((int) (progress * 255)) << 24) | 0x0b0b0b);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(left, y, 0);
        ctx.getMatrices().scale(scale, scale, 1);
        ctx.fill(0, 0, PANEL_WIDTH, PANEL_HEIGHT, 0xff151515);
        ctx.drawBorder(0, 0, PANEL_WIDTH, PANEL_HEIGHT, 0xff454545);
        ctx.fill(1, 1, PANEL_WIDTH - 1, 38, 0xff222222);
        ctx.fill(1, 38, 117, PANEL_HEIGHT - 1, 0xff1c1c1c);
        ctx.fill(117, 38, 118, PANEL_HEIGHT - 1, 0xff343434);
        label(ctx, "Обложки профиля", 14, 13, INK);
        button(ctx, "Обновить с GitHub", 322, 8, 120, 22, mx, my, false);
        button(ctx, "Обложки", 9, 49, 100, 22, mx, my, true);
        button(ctx, "Стандартная", 9, 204, 100, 20, mx, my, ProfileCovers.selected.isEmpty());

        var covers = Catalog.covers;
        page = Math.min(page, pageCount() - 1);
        int count = Math.min(PAGE_SIZE, covers.size() - page * PAGE_SIZE);
        for (int slot = 0; slot < count; slot++) {
            var cover = covers.get(page * PAGE_SIZE + slot);
            int x = GRID + slot % 3 * 105;
            int cardY = 48 + slot / 3 * 73;
            boolean active = cover.id().equals(ProfileCovers.selected);
            boolean hover = inside(mx, my, x, cardY, 99, 67);
            ctx.fill(x, cardY, x + 99, cardY + 67, hover ? 0xff343434 : 0xff252525);
            ctx.drawBorder(x, cardY, 99, 67, active ? INK : hover ? 0xff9c9c9c : 0xff484848);
            boolean animated = cover.frames().size() > 1;
            var frame = Catalog.texture(cover.frames().getFirst());
            if (animated && (hover || active)) {
                Catalog.preload(cover);
                var next = Catalog.texture(cover.frame(now));
                if (next != null) frame = next;
            }
            if (frame != null) {
                ctx.drawTexture(RenderLayer::getGuiTextured, frame, x + 4, cardY + 4,
                        0, 1, 91, 46, 176, 89, 256, 256);
            }
            label(ctx, animated ? "Анимация" : "Обложка", x + 5, cardY + 53, active ? INK : MUTED);
            if (active) ctx.fill(x + 89, cardY + 56, x + 93, cardY + 60, INK);
        }
        if (covers.isEmpty()) {
            label(ctx, Catalog.failed ? "Каталог недоступен" : "Загрузка обложек…", GRID, 58, MUTED);
        }
        ctx.fill(GRID, 197, 442, 198, 0xff383838);
        label(ctx, covers.size() + " обложек", GRID, 211, MUTED);
        button(ctx, "<", 340, 203, 23, 22, mx, my, false);
        center(ctx, (page + 1) + " / " + pageCount(), 391, 209, MUTED);
        button(ctx, ">", 419, 203, 23, 22, mx, my, false);
        ctx.getMatrices().pop();
    }

    private void label(DrawContext ctx, String text, int x, int y, int color) {
        ctx.drawText(textRenderer, styled(text), x, y, color, false);
    }

    private void center(DrawContext ctx, String text, int x, int y, int color) {
        Text label = styled(text);
        ctx.drawText(textRenderer, label, x - textRenderer.getWidth(label) / 2, y, color, false);
    }

    private static Text styled(String text) {
        return Text.literal(text).styled(style -> style.withFont(FONT));
    }

    private void button(DrawContext ctx, String text, int x, int y, int w, int h,
                        double mx, double my, boolean selected) {
        boolean hover = inside(mx, my, x, y, w, h);
        int fill = selected ? 0xffededed : hover ? 0xff3e3e3e : 0xff2a2a2a;
        ctx.fill(x, y, x + w, y + h, fill);
        ctx.drawBorder(x, y, w, h, selected ? 0xfffafafa : 0xff555555);
        center(ctx, text, x + w / 2, y + (h - 10) / 2, selected ? 0xff161616 : INK);
    }

    private int pageCount() {
        return Math.max(1, (Catalog.covers.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private void turn(int direction) {
        page = Math.max(0, Math.min(pageCount() - 1, page + direction));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0) turn(vertical > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        float progress = Math.min(1, (Util.getMeasuringTimeMs() - opened) / 190f);
        x = (x - left) / scale;
        y = (y - top - slide(progress)) / scale;
        if (inside(x, y, 322, 8, 120, 22)) {
            Catalog.retry();
            return true;
        }
        if (inside(x, y, 9, 204, 100, 20)) {
            ProfileCovers.select("");
            return true;
        }
        if (inside(x, y, 340, 203, 23, 22) || inside(x, y, 419, 203, 23, 22)) {
            turn(x < 400 ? -1 : 1);
            return true;
        }
        var covers = Catalog.covers;
        for (int slot = 0; slot < PAGE_SIZE && page * PAGE_SIZE + slot < covers.size(); slot++) {
            if (inside(x, y, GRID + slot % 3 * 105, 48 + slot / 3 * 73, 99, 67)) {
                var cover = covers.get(page * PAGE_SIZE + slot);
                ProfileCovers.select(cover.id());
                Catalog.preload(cover);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            turn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_R) {
            Catalog.retry();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private float slide(float progress) {
        float remaining = 1f - progress;
        return 14 * remaining * remaining * remaining;
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }
}
