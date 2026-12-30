package com.voidrecord.client.mixin;

import com.voidrecord.client.style.Styles;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** All text on our screens gets colors that go with the style, and no shadow. */
@Mixin(GuiTextRenderState.class)
public abstract class StyleTextMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static FormattedCharSequence voidrecord$colors(FormattedCharSequence text) { return Styles.text(text); }

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static int voidrecord$color(int color) { return Styles.text(color); }

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static boolean voidrecord$shadow(boolean shadow) { return shadow && !Styles.isActive(); }
}
