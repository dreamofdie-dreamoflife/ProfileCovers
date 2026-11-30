package dev.profilecovers;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

final class CoversScreen extends Screen {
    private static final int CARD_HEIGHT = 58;
    private final long opened = Util.getMeasuringTimeMs();
    private float scroll;
    private float destination;
    private int left, top, panelWidth, panelHeight, columns, cardWidth;

    CoversScreen() {
        super(Text.literal("Обложки профиля"));
        Catalog.retry();
    }

    @Override
    protected void init() {
        panelWidth = Math.min(510, width - 24);
        panelHeight = Math.min(344, height - 24);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        columns = Math.max(1, (panelWidth - 24) / 112);
        cardWidth = (panelWidth - 26 - (columns - 1) * 8) / columns;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        float progress = Math.min(1, (now - opened) / 180f);
        int offset = Math.round(12 * (1 - progress) * (1 - progress) * (1 - progress));
        ctx.fill(0, 0, width, height, ((int) (progress * 150)) << 24);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, offset, 0);
        mouseY -= offset;
        int right = left + panelWidth;
        int bottom = top + panelHeight;
        ctx.fill(left, top, right, bottom, 0xff1e1e1e);
        ctx.drawBorder(left, top, panelWidth, panelHeight, 0xff545454);
        ctx.fill(left + 1, top + 1, right - 1, top + 36, 0xff2b2b2b);
        ctx.drawText(textRenderer, title, left + 12, top + 14, 0xffeeeeee, false);
        int resetX = right - 112;
        ctx.fill(resetX, top + 8, right - 12, top + 28,
                inside(mouseX, mouseY, resetX, top + 8, 100, 20) ? 0xff505050 : 0xff393939);
        ctx.drawCenteredTextWithShadow(textRenderer, "Стандартная", resetX + 50, top + 14,
                ProfileCovers.selected.isEmpty() ? 0xffffffff : 0xffc0c0c0);

        var covers = Catalog.covers;
        int viewTop = top + 44;
        int viewBottom = bottom - 20;
        ctx.enableScissor(left + 8, viewTop, right - 8, viewBottom);
        destination = Math.max(0, Math.min(destination, maxScroll()));
        scroll += (destination - scroll) * Math.min(1, 0.18f * Math.max(1, delta));
        if (covers.isEmpty()) {
            String message = Catalog.failed ? "Каталог недоступен. Нажми R для повтора." : "Загрузка обложек…";
            ctx.drawCenteredTextWithShadow(textRenderer, message, width / 2, (viewTop + viewBottom) / 2, 0xffbcbcbc);
        }
        for (int i = 0; i < covers.size(); i++) {
            int x = left + 10 + i % columns * (cardWidth + 8);
            int y = viewTop + i / columns * (CARD_HEIGHT + 8) - (int) scroll;
            if (y + CARD_HEIGHT <= viewTop || y >= viewBottom) continue;
            var cover = covers.get(i);
            boolean selected = cover.id().equals(ProfileCovers.selected);
            boolean hovered = mouseY >= viewTop && mouseY < viewBottom
                    && inside(mouseX, mouseY, x, y, cardWidth, CARD_HEIGHT);
            ctx.fill(x, y, x + cardWidth, y + CARD_HEIGHT, hovered ? 0xff454545 : 0xff303030);
            ctx.drawBorder(x, y, cardWidth, CARD_HEIGHT, selected ? 0xffefefef : hovered ? 0xff929292 : 0xff4e4e4e);
            boolean animated = cover.frames().size() > 1;
            var frame = Catalog.texture(cover.frames().getFirst());
            if (animated && (hovered || selected)) {
                Catalog.preload(cover);
                var next = Catalog.texture(cover.frame(now));
                if (next != null) frame = next;
            }
            if (frame != null) {
                int previewWidth = Math.min(cardWidth - 8, 98);
                int previewHeight = previewWidth * 89 / 176;
                ctx.drawTexture(RenderLayer::getGuiTextured, frame, x + (cardWidth - previewWidth) / 2,
                        y + (CARD_HEIGHT - previewHeight) / 2, 0, 1, previewWidth, previewHeight, 176, 89, 256, 256);
            }
            if (animated) {
                ctx.fill(x + cardWidth - 20, y + 4, x + cardWidth - 4, y + 16, 0xdd222222);
                ctx.drawCenteredTextWithShadow(textRenderer, ">", x + cardWidth - 12, y + 6, 0xffeeeeee);
            }
        }
        ctx.disableScissor();
        ctx.fill(left + 1, bottom - 18, right - 1, bottom - 1, 0xff262626);
        ctx.drawText(textRenderer, covers.size() + " обложек", left + 12, bottom - 13, 0xffa7a7a7, false);
        ctx.drawText(textRenderer, "Esc", right - 27, bottom - 13, 0xffa7a7a7, false);
        ctx.getMatrices().pop();
    }

    private int maxScroll() {
        int rows = (Catalog.covers.size() + columns - 1) / columns;
        return Math.max(0, rows * (CARD_HEIGHT + 8) - 8 - (panelHeight - 64));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        destination = (float) Math.max(0, Math.min(maxScroll(), destination - vertical * 54));
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        if (inside(x, y, left + panelWidth - 112, top + 8, 100, 20)) {
            ProfileCovers.select("");
            return true;
        }
        if (y < top + 44 || y >= top + panelHeight - 20) return false;
        var covers = Catalog.covers;
        for (int i = 0; i < covers.size(); i++) {
            int cardX = left + 10 + i % columns * (cardWidth + 8);
            int cardY = top + 44 + i / columns * (CARD_HEIGHT + 8) - (int) scroll;
            if (inside(x, y, cardX, cardY, cardWidth, CARD_HEIGHT)) {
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

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }
}
