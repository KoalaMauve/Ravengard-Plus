package com.seniors.ravengardplus.client.mixin;

import com.seniors.ravengardplus.client.GuiQuads;
import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.ScreenCompat;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import com.seniors.ravengardplus.client.item.BlockedItems;
import com.seniors.ravengardplus.client.item.LoreValueParser;
import com.seniors.ravengardplus.client.item.CrownReplacementDetector;
import com.seniors.ravengardplus.client.salvage.SalvageAdvisor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public class GuiGraphicsExtractorMixin {
	@Unique
	private static final float ravengardPlus$CROWN_VALUE_SCALE = 0.6F;
	@Unique
	private static final int ravengardPlus$BLOCKED_COLOR = 0xFFFF3B3B;

	@Inject(
			method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
			at = @At("TAIL")
	)
	private void ravengardPlus$drawCrownValue(
			LivingEntity entity,
			Level level,
			ItemStack stack,
			int x,
			int y,
			int seed,
			CallbackInfo callbackInfo
	) {
		RavengardConfig config = RavengardConfig.HANDLER.instance();
		GuiGraphicsExtractor graphics = (GuiGraphicsExtractor) (Object) this;
		if (config.mostValuableHighlightEnabled && CrownReplacementDetector.isMostValuableContainerItem(stack)
				&& !(config.crownReplacementEnabled && CrownReplacementDetector.isRejectedContainerItem(stack))) {
			// A light tint keeps the item readable, and the solid outline keeps it easy to spot
			int color = config.mostValuableHighlightColor.getRGB() & 0x00FFFFFF;
			GuiQuads.fill(graphics, x, y, x + 16, y + 16, color | 0x40000000);
			GuiQuads.outline(graphics, x, y, 16, 16, color | 0xFF000000);
		}
		if (config.crownReplacementEnabled) {
			if (CrownReplacementDetector.isCheapest(stack)) {
				GuiQuads.fill(graphics, x, y, x + 16, y + 16, 0x66FFFFFF);
			} else if (CrownReplacementDetector.isRejectedContainerItem(stack)) {
				GuiQuads.fill(graphics, x, y, x + 16, y + 16, 0x70C0C0C0);
			}
		}
		// Drawn outside the container check too, so the hotbar shows which items can't be dropped
		if (BlockedItems.isBlocked(stack)) {
			GuiQuads.outline(graphics, x - 1, y - 1, 18, 18, ravengardPlus$BLOCKED_COLOR);
		}
		Screen screen = ScreenCompat.get(Minecraft.getInstance());
		if (!Ravengard.inside() || Ravengard.isMenuItem(stack) || !(screen instanceof AbstractContainerScreen<?>)) {
			return;
		}
		SalvageAdvisor.Status salvage = SalvageAdvisor.status(stack);
		if (salvage != null && salvage.tint() != 0) {
			GuiQuads.fill(graphics, x, y, x + 16, y + 16, salvage.tint());
		}
		boolean showValue = config.crownValueOverlayEnabled && !Ravengard.isSalvagingMenu(screen);
		if (!showValue && salvage == null) {
			return;
		}
		// In a shop the price to pay matters more than what the item sells for
		LoreValueParser.Display display = LoreValueParser.findPurchase(stack);
		if (display == null) {
			display = LoreValueParser.findDisplay(stack, "Crown");
		}
		if (display == null) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		int valueX = Math.round(x / ravengardPlus$CROWN_VALUE_SCALE);
		int valueY = Math.round((y - 1) / ravengardPlus$CROWN_VALUE_SCALE);
		graphics.pose().pushMatrix();
		graphics.pose().scale(ravengardPlus$CROWN_VALUE_SCALE, ravengardPlus$CROWN_VALUE_SCALE);
		// The salvage mark takes the crown icon's place, so it's still there while the value is hidden
		if (salvage != null) {
			graphics.text(font, salvage.symbol(), valueX, valueY, salvage.symbolColor(), true);
			valueX += font.width(salvage.symbol());
		} else if (config.crownValueOverlayShowGlyph && !display.glyph().isEmpty()) {
			graphics.text(font, display.glyph(), valueX, valueY, config.crownValueOverlayGlyphColor.getRGB(), true);
			valueX += font.width(display.glyph());
		}
		if (showValue) {
			graphics.text(font, display.value(), valueX, valueY, config.crownValueOverlayColor.getRGB(), true);
		}
		graphics.pose().popMatrix();
	}
}
