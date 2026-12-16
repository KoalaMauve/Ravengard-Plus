package com.seniors.ravengardplus.client.mixin;

import com.seniors.ravengardplus.client.accessory.AccessorySlotHint;
import com.seniors.ravengardplus.client.item.InventoryTotal;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryScreen.class)
public class InventoryScreenMixin {
	@Inject(method = "extractLabels", at = @At("TAIL"))
	private void ravengardPlus$drawInventoryTotal(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo callbackInfo) {
		InventoryTotal.draw(graphics);
		AccessorySlotHint.draw(graphics, ((InventoryScreen) (Object) this).getMenu());
	}
}
