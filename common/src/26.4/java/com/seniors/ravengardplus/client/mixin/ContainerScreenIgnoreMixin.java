package com.seniors.ravengardplus.client.mixin;

import com.seniors.ravengardplus.client.item.BlockedItems;
import com.seniors.ravengardplus.client.item.IgnoredItems;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Keybinds don't fire while a screen is open, so the container screen reads the ignore key itself
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenIgnoreMixin {
	@Shadow
	protected abstract SlotWidget getHoveredSlot();

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void ravengardPlus$ignoreHoveredItem(KeyEvent event, CallbackInfoReturnable<Boolean> callbackInfo) {
		SlotWidget widget = getHoveredSlot();
		Slot hoveredSlot = widget == null ? null : widget.slot();
		if (IgnoredItems.handleKey(event, hoveredSlot) || BlockedItems.handleKey(event, hoveredSlot)) {
			callbackInfo.setReturnValue(true);
		}
	}
}
