package com.seniors.ravengardplus.client.item;

import com.seniors.ravengardplus.client.Ravengard;
import com.seniors.ravengardplus.client.armor.DefenseTotal;
import com.seniors.ravengardplus.client.config.RavengardConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;

public final class InventoryTotal {
	private static final int TOTAL_RIGHT_X = 168;
	private static final int TOTAL_Y = 75;
	private static final int DEFENSE_GAP = 6;
	private static ItemStack[] cachedItems = new ItemStack[0];
	private static String cachedGlyph = "";
	private static String cachedTotal = "0";
	private static boolean cachedHasRavengardItem;

	private InventoryTotal() {
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !Ravengard.inside()) {
			return;
		}
		int defenseRightX = RavengardConfig.HANDLER.instance().inventoryTotalEnabled ? drawCrowns(graphics, client) : TOTAL_RIGHT_X;
		DefenseTotal.draw(graphics, client.font, client.player, defenseRightX, TOTAL_Y);
	}

	// Returns where the defense total ends: left of the crowns, or in their place when there are none
	private static int drawCrowns(GuiGraphicsExtractor graphics, Minecraft client) {
		RavengardConfig config = RavengardConfig.HANDLER.instance();
		Inventory inventory = client.player.getInventory();
		int size = inventory.getContainerSize();
		boolean changed = cachedItems.length != size;
		for (int index = 0; !changed && index < size; index++) {
			changed = !ItemStack.matches(inventory.getItem(index), cachedItems[index]);
		}
		if (changed) {
			cachedItems = new ItemStack[size];
			BigDecimal total = BigDecimal.ZERO;
			cachedGlyph = "";
			cachedHasRavengardItem = false;
			for (int index = 0; index < size; index++) {
				ItemStack stack = inventory.getItem(index);
				cachedItems[index] = stack.copy();
				Identifier itemModel = stack.get(DataComponents.ITEM_MODEL);
				if (itemModel != null && itemModel.getNamespace().equals("hypixel_ravengard")) {
					cachedHasRavengardItem = true;
				}
				LoreValueParser.Display display = LoreValueParser.findDisplay(stack, "Crown");
				if (display == null) {
					continue;
				}

				total = total.add(display.amount().multiply(BigDecimal.valueOf(stack.getCount())));
				if (cachedGlyph.isEmpty()) {
					cachedGlyph = display.glyph();
				}
			}
			cachedTotal = total.stripTrailingZeros().toPlainString();
		}
		if (!cachedHasRavengardItem) {
			return TOTAL_RIGHT_X;
		}

		Font font = client.font;
		boolean showGlyph = config.crownValueOverlayShowGlyph && !cachedGlyph.isEmpty();
		int width = font.width(cachedTotal) + (showGlyph ? font.width(cachedGlyph) : 0);
		int drawX = TOTAL_RIGHT_X - width;
		int start = drawX;
		if (showGlyph) {
			graphics.text(font, cachedGlyph, drawX, TOTAL_Y, config.crownValueOverlayGlyphColor.getRGB(), true);
			drawX += font.width(cachedGlyph);
		}
		graphics.text(font, cachedTotal, drawX, TOTAL_Y, config.crownValueOverlayColor.getRGB(), true);
		return start - DEFENSE_GAP;
	}
}
