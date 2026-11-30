package dev.profilecovers.mixin;

import dev.profilecovers.Catalog;
import net.minecraft.client.font.BakedGlyph;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.TextRenderLayerSet;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.Map;

@Mixin(FontStorage.class)
public abstract class ProfileFontMixin {
    @Shadow @Final private Identifier id;

    @Unique private static final Identifier PROFILE_FONT = Identifier.ofVanilla("profile");
    @Unique private final Map<Identifier, BakedGlyph> profilecovers$frames = new HashMap<>();

    @Inject(method = "getBaked", at = @At("HEAD"), cancellable = true)
    private void profilecovers$substitute(int codepoint, CallbackInfoReturnable<BakedGlyph> cir) {
        if ((codepoint != 'B' && codepoint != 'E') || !PROFILE_FONT.equals(id)) return;
        Catalog.Cover cover = Catalog.active();
        if (cover == null) return;
        Identifier texture = Catalog.texture(cover.frame(Util.getMeasuringTimeMs()));
        if (texture == null) texture = Catalog.texture(cover.frames().getFirst());
        if (texture == null) return;
        cir.setReturnValue(profilecovers$frames.computeIfAbsent(texture, frame ->
                new BakedGlyph(TextRenderLayerSet.of(frame), 0, 1, 0, 1, 0, 176, -6, 84)));
    }
}
