package com.seniors.ravengardplus.client.mixin;

import com.seniors.ravengardplus.client.item.BlockedItems;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Cancelling here skips both the client-side click and the packet, so the menu stays in sync with the server
@Mixin(MultiPlayerGameMode.class)
public class BlockedItemDropMixin {
	@Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
	private void ravengardPlus$keepBlockedItem(int containerId, int slotNum, int buttonNum, ContainerInput input, Player player, CallbackInfo callbackInfo) {
		if (player.containerMenu.containerId == containerId && BlockedItems.refusesInput(player.containerMenu, slotNum, input)) {
			callbackInfo.cancel();
		}
	}
}
