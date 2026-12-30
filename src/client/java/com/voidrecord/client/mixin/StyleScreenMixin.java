package com.voidrecord.client.mixin;

import com.voidrecord.client.style.Styles;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;

/** Everything on a screen, also its background and tooltips. */
@Mixin(Screen.class)
public abstract class StyleScreenMixin {
    @WrapMethod(method = "extractRenderStateWithTooltipAndSubtitles")
    private void voidrecord$styled(GuiGraphicsExtractor ctx, Operation<Void> original) { Styles.draw((Screen) (Object) this, () -> original.call(ctx)); }
}
