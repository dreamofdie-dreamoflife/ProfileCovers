package dev.profilecovers.mixin;

import dev.profilecovers.Catalog;
import net.minecraft.client.font.BakedGlyph;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.RenderableGlyph;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@Mixin(FontStorage.class)
public abstract class ProfileFontMixin {
    @Shadow @Final private Identifier id;
    @Shadow protected abstract BakedGlyph bake(RenderableGlyph glyph);

    @Unique private final Map<String, BakedGlyph> profilecovers$frames = new HashMap<>();

    @Inject(method = "closeGlyphAtlases", at = @At("HEAD"))
    private void profilecovers$clear(CallbackInfo ci) {
        profilecovers$frames.clear();
    }

    @Inject(method = "getBaked", at = @At("HEAD"), cancellable = true)
    private void profilecovers$substitute(int codepoint, CallbackInfoReturnable<BakedGlyph> cir) {
        if ((codepoint != 'B' && codepoint != 'E') || !id.equals(Identifier.ofVanilla("profile"))) return;
        Catalog.Cover cover = Catalog.active();
        if (cover == null) return;
        String frame = cover.frame(Util.getMeasuringTimeMs());
        BakedGlyph cached = profilecovers$frames.get(frame);
        if (cached != null) {
            cir.setReturnValue(cached);
            return;
        }
        try {
            byte[] bytes = Catalog.pixels(frame);
            if (bytes == null) bytes = Catalog.pixels(cover.frames().getFirst());
            if (bytes == null) return;
            boolean exactFrame = Catalog.pixels(frame) != null;
            try (NativeImage image = NativeImage.read(bytes)) {
                if (image.getWidth() != 256 || image.getHeight() != 256) return;
                BakedGlyph baked = bake(new RenderableGlyph() {
                    public int getWidth() { return 176; }
                    public int getHeight() { return 90; }
                    public float getOversample() { return 1; }
                    public float getAscent() { return 13; }
                    public boolean hasColor() { return true; }
                    public void upload(int x, int y) { image.upload(0, x, y, 0, 0, 176, 90, false); }
                });
                if (exactFrame) profilecovers$frames.put(frame, baked);
                cir.setReturnValue(baked);
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep the server glyph when the remote texture is unavailable.
        }
    }
}
