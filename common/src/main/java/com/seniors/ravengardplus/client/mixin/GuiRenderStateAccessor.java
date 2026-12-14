package com.seniors.ravengardplus.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Vanilla has no public way to submit a custom picture-in-picture state
@Mixin(GuiGraphicsExtractor.class)
public interface GuiRenderStateAccessor {
	@Accessor("guiRenderState")
	GuiRenderState ravengardPlus$getGuiRenderState();
}
