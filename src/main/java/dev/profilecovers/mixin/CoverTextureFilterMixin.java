package dev.profilecovers.mixin;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.Identifier;
import net.minecraft.util.TriState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(RenderLayer.class)
abstract class CoverTextureFilterMixin {
    @ModifyArgs(
            method = {"method_34834", "method_37348", "method_36437"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RenderPhase$Texture;<init>(Lnet/minecraft/util/Identifier;Lnet/minecraft/util/TriState;Z)V")
    )
    private static void profilecovers$filterCoverText(Args args) {
        Identifier texture = args.get(0);
        if (texture.getNamespace().equals("profilecovers") && texture.getPath().startsWith("remote/")) {
            args.set(1, TriState.TRUE);
        }
    }
}
