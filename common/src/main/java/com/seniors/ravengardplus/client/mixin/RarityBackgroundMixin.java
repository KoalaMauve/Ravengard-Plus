package com.seniors.ravengardplus.client.mixin;

import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.IsCarried;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// The server pack draws the rarity background behind items only when they aren't carried, so reporting them as
// carried hides it in the Salvaging menu without replacing any texture
@Mixin(IsCarried.class)
public class RarityBackgroundMixin {
	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private void ravengardPlus$hideRarityBackground(ItemStack itemStack, ClientLevel level, LivingEntity owner, int seed, ItemDisplayContext displayContext,
			CallbackInfoReturnable<Boolean> callbackInfo) {
		if (displayContext == ItemDisplayContext.GUI && Ravengard.inside() && !Ravengard.isMenuItem(itemStack)
				&& Ravengard.isSalvagingMenu(ScreenCompat.get(Minecraft.getInstance()))) {
			callbackInfo.setReturnValue(true);
		}
	}
}
